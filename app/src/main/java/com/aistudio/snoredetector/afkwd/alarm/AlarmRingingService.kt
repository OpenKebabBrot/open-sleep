package com.aistudio.snoredetector.afkwd.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.aistudio.snoredetector.afkwd.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that plays the loud alarm tone + vibration, displays the lockscreen
 * full-screen intent notification, and handles Snooze (keeps night running + posts snooze
 * notification with Dismiss) vs Dismiss (ends the night recording if active).
 */
class AlarmRingingService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackToneJob: Job? = null
    private var autoSilenceJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var previousAlarmVolume: Int? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SNOOZE -> {
                handleSnooze()
                return START_NOT_STICKY
            }
            ACTION_DISMISS -> {
                handleDismiss()
                return START_NOT_STICKY
            }
            else -> {
                val isSnooze = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
                val retryCount = intent?.getIntExtra(AlarmScheduler.EXTRA_RETRY_COUNT, 0) ?: 0
                startRinging(isSnooze, retryCount)
                return START_NOT_STICKY
            }
        }
    }

    private fun startRinging(isSnooze: Boolean, retryCount: Int) {
        val settings = AlarmSettings(applicationContext)
        val state = settings.read()

        createAlarmNotificationChannels()
        val notification = buildAlarmNotification(state.snoozeMinutes, isSnooze)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, ALARM_NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed for alarm (retry=$retryCount); rescheduling", e)
            AlarmTriggerReceiver.releaseHandoffWakeLock()
            AlarmScheduler.scheduleStartRetry(
                context = applicationContext,
                isSnooze = isSnooze,
                nextRetryCount = retryCount + 1
            )
            stopSelf()
            return
        }

        // Foreground promotion succeeded: clear the one-time trigger so it never repeats on its own.
        settings.update { it.copy(armedTriggerAtMillis = 0L, isSnoozed = false) }
        AlarmScheduler.cancelSnoozeNotification(applicationContext)

        _isSnoozeRing.value = isSnooze
        _isRinging.value = true

        acquireWakeLock()
        AlarmTriggerReceiver.releaseHandoffWakeLock()
        startLoudAudio(state.ringtoneUri)
        startVibration()
        launchRingingActivity(isSnooze)

        autoSilenceJob?.cancel()
        autoSilenceJob = serviceScope.launch {
            delay(MAX_RING_DURATION_MS)
            Log.w(TAG, "Auto-silencing alarm after ${MAX_RING_DURATION_MS / 60_000} min")
            withContext(Dispatchers.Main) {
                postMissedAlarmNotification(state.hour, state.minute)
                stopRingingAndSelf()
            }
        }
    }

    private fun handleSnooze() {
        Log.i(TAG, "Alarm snoozed (keeping sleep recording active)")
        val result = AlarmScheduler.scheduleSnooze(applicationContext)
        if (result !is ScheduleResult.Scheduled) {
            // Do not silently drop the alarm if scheduling snooze failed: keep ringing.
            Log.e(TAG, "Snooze scheduling failed ($result); keeping alarm ringing")
            return
        }
        postSnoozeNotification(result.triggerAtMillis)
        // Intentionally do NOT stop SnoreDetectionService on snooze (ROADMAP 2.3).
        stopRingingAndSelf()
    }

    private fun handleDismiss() {
        Log.i(TAG, "Alarm dismissed (ending sleep recording if active)")
        // Clear any armed trigger but keep preference so next night's "Schlafen gehen" arms it again.
        AlarmScheduler.cancelArmed(applicationContext, disablePreference = false)
        AlarmScheduler.stopNightRecording(applicationContext)
        stopRingingAndSelf()
    }

    private fun stopRingingAndSelf() {
        autoSilenceJob?.cancel()
        stopAudio()
        stopVibration()
        releaseWakeLock()
        _isRinging.value = false
        _isSnoozeRing.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "open-sleep::AlarmRinging").apply {
            setReferenceCounted(false)
            acquire(MAX_RING_DURATION_MS + 10_000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun startLoudAudio(configuredUri: String?) {
        stopAudio()
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (audioManager != null) {
            requestAlarmAudioFocus(audioManager, attrs)
            boostAlarmVolume(audioManager)
        }

        val candidates = buildList {
            configuredUri?.let { runCatching { Uri.parse(it) }.getOrNull()?.let(::add) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let(::add)
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let(::add)
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let(::add)
        }.distinct()

        for (uri in candidates) {
            var player: MediaPlayer? = null
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(applicationContext, uri)
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    setOnErrorListener { failed, what, extra ->
                        Log.w(TAG, "MediaPlayer runtime error ($what/$extra); switching to fallback tone")
                        runCatching { failed.release() }
                        if (mediaPlayer === failed) mediaPlayer = null
                        startFallbackTone()
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                runCatching { player?.release() }
                Log.w(TAG, "Failed to play alarm URI $uri: ${e.message}")
            }
        }

        startFallbackTone()
    }

    private fun startFallbackTone() {
        if (fallbackToneJob?.isActive == true) return
        // Last-resort audible fallback so a missing/corrupt ringtone never fails silently.
        fallbackToneJob = serviceScope.launch {
            var tone: ToneGenerator? = null
            try {
                tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                while (isActive) {
                    tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 800)
                    delay(1200)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Fallback ToneGenerator failed", e)
            } finally {
                runCatching { tone?.release() }
            }
        }
    }

    private fun boostAlarmVolume(audioManager: AudioManager) {
        try {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (max > 0 && current < max) {
                previousAlarmVolume = current
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not boost alarm volume (DND policy): ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Could not boost alarm volume: ${e.message}")
        }
    }

    private fun restoreAlarmVolume(audioManager: AudioManager) {
        val prev = previousAlarmVolume ?: return
        previousAlarmVolume = null
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore alarm volume: ${e.message}")
        }
    }

    private fun requestAlarmAudioFocus(audioManager: AudioManager, attrs: AudioAttributes) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not request audio focus: ${e.message}")
        }
    }

    private fun abandonAlarmAudioFocus(audioManager: AudioManager) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAudio() {
        fallbackToneJob?.cancel()
        fallbackToneJob = null
        mediaPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        mediaPlayer = null
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            restoreAlarmVolume(audioManager)
            abandonAlarmAudioFocus(audioManager)
        }
    }

    private fun startVibration() {
        try {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = longArrayOf(0, 600, 400)
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_ALARM)
                        .build()
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    @Suppress("DEPRECATION")
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, 0)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }
    }

    private fun stopVibration() {
        runCatching { getVibrator()?.cancel() }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun launchRingingActivity(isSnooze: Boolean) {
        val intent = Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        runCatching { startActivity(intent) }
    }

    private fun createAlarmNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ringingChannel = NotificationChannel(
                ALARM_CHANNEL_ID,
                "Wecker",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Klingelnder Wecker mit Schlummern und Ausschalten"
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null) // Service plays loud alarm audio directly
                enableVibration(false)
            }
            val statusChannel = NotificationChannel(
                ALARM_STATUS_CHANNEL_ID,
                "Wecker-Status",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Zeigt laufendes Schlummern und verpasste Wecker"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(ringingChannel)
            nm.createNotificationChannel(statusChannel)
        }
    }

    private fun buildAlarmNotification(snoozeMinutes: Int, isSnooze: Boolean): Notification {
        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            REQ_FULL_SCREEN,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePendingIntent = PendingIntent.getService(
            this,
            REQ_SNOOZE,
            Intent(this, AlarmRingingService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPendingIntent = PendingIntent.getService(
            this,
            REQ_DISMISS,
            Intent(this, AlarmRingingService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (isSnooze) "open-sleep · Schlummer-Wecker" else "open-sleep · Wecker")
            .setContentText("Tippen zum Öffnen, schlummern oder ausschalten")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "Schlummern ($snoozeMinutes Min.)", snoozePendingIntent)
            .addAction(0, "Ausschalten", dismissPendingIntent)
            .build()
    }

    private fun postSnoozeNotification(triggerAtMillis: Long) {
        createAlarmNotificationChannels()
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissSnoozeIntent = PendingIntent.getBroadcast(
            this,
            REQ_DISMISS_SNOOZE,
            Intent(this, AlarmDismissReceiver::class.java).apply {
                action = AlarmScheduler.ACTION_DISMISS_SNOOZE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = AlarmSettings.formatTriggerLabel(triggerAtMillis)
        val notification = NotificationCompat.Builder(this, ALARM_STATUS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("open-sleep · Wecker schlummert")
            .setContentText("Klingelt wieder $label")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openAppIntent)
            .addAction(0, "Ausschalten", dismissSnoozeIntent)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(SNOOZE_NOTIFICATION_ID, notification)
    }

    private fun postMissedAlarmNotification(hour: Int, minute: Int) {
        createAlarmNotificationChannels()
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALARM_STATUS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("open-sleep · Wecker verpasst")
            .setContentText("Wecker um ${AlarmSettings.formatTime(hour, minute)} wurde nach 30 Min. beendet.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(MISSED_NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        autoSilenceJob?.cancel()
        stopAudio()
        stopVibration()
        releaseWakeLock()
        AlarmTriggerReceiver.releaseHandoffWakeLock()
        _isRinging.value = false
        _isSnoozeRing.value = false
        serviceJob.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmRingingService"

        const val ALARM_CHANNEL_ID = "open_sleep_alarm_channel"
        const val ALARM_STATUS_CHANNEL_ID = "open_sleep_alarm_status_channel"
        const val ALARM_NOTIFICATION_ID = 54330
        const val SNOOZE_NOTIFICATION_ID = 54331
        const val MISSED_NOTIFICATION_ID = 54332

        const val ACTION_START_RINGING = "io.github.openkebabbrot.opensleep.ACTION_START_RINGING"
        const val ACTION_SNOOZE = "io.github.openkebabbrot.opensleep.ACTION_SNOOZE"
        const val ACTION_DISMISS = "io.github.openkebabbrot.opensleep.ACTION_DISMISS"

        private const val REQ_FULL_SCREEN = 41010
        private const val REQ_SNOOZE = 41011
        private const val REQ_DISMISS = 41012
        private const val REQ_OPEN_APP = 41013
        private const val REQ_DISMISS_SNOOZE = 41014
        private const val MAX_RING_DURATION_MS = 30 * 60 * 1000L

        private val _isRinging = MutableStateFlow(false)
        val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

        private val _isSnoozeRing = MutableStateFlow(false)
        val isSnoozeRing: StateFlow<Boolean> = _isSnoozeRing.asStateFlow()
    }
}
