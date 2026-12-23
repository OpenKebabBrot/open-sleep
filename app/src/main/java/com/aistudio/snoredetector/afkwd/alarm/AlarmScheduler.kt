package com.aistudio.snoredetector.afkwd.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aistudio.snoredetector.afkwd.MainActivity
import com.aistudio.snoredetector.afkwd.data.ErrorLogger
import com.aistudio.snoredetector.afkwd.service.SnoreDetectionService
import java.util.TimeZone

sealed class ScheduleResult {
    data class Scheduled(val triggerAtMillis: Long) : ScheduleResult()
    data object PermissionDenied : ScheduleResult()
    data class Error(val message: String) : ScheduleResult()
}

/**
 * Schedules, cancels, dismisses, and restores one-time alarms via [AlarmManager.setAlarmClock].
 * Independent of [SnoreDetectionService] so the alarm still fires if sleep recording crashes
 * or is not running.
 */
object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    const val ACTION_ALARM_TRIGGER = "io.github.openkebabbrot.opensleep.ACTION_ALARM_TRIGGER"
    const val ACTION_DISMISS_SNOOZE = "io.github.openkebabbrot.opensleep.ACTION_DISMISS_SNOOZE"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_RETRY_COUNT = "extra_retry_count"

    private const val REQ_ALARM_TRIGGER = 41001
    private const val REQ_ALARM_SHOW = 41002

    // If a reboot or clock jump crosses the alarm minute, still ring within 15 minutes; older alarms are discarded.
    internal const val MISSED_WINDOW_MS = 15 * 60 * 1000L
    // Retry window exceeds Android 15's 20 s post-BOOT_COMPLETED FGS restriction window.
    internal const val START_RETRY_DELAY_MS = 30 * 1000L
    internal const val MAX_START_RETRIES = 3

    // Overridable in unit tests to simulate startForegroundService rejection (e.g. Android 15 boot window).
    internal var serviceStarter: (Context, Intent) -> Unit = { ctx, intent ->
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.canUseFullScreenIntent()
    }

    fun areAlarmNotificationsReady(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            val channel = nm.getNotificationChannel(AlarmRingingService.ALARM_CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    fun isUserUnlocked(context: Context): Boolean {
        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return true
        return um.isUserUnlocked
    }

    fun scheduleNext(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): ScheduleResult {
        cancelSnoozeNotification(context)
        val settings = AlarmSettings(context)
        val current = settings.read()
        val triggerAt = AlarmSettings.computeNextTriggerMillis(
            hour = current.hour,
            minute = current.minute,
            nowMillis = nowMillis,
            zone = zone
        )
        return scheduleExact(context, triggerAt, isSnooze = false, enablePreference = true)
    }

    fun scheduleSnooze(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduleResult {
        val settings = AlarmSettings(context)
        val snoozeMs = settings.read().snoozeMinutes * 60_000L
        return scheduleExact(context, nowMillis + snoozeMs, isSnooze = true, enablePreference = null)
    }

    internal fun scheduleStartRetry(
        context: Context,
        isSnooze: Boolean,
        nextRetryCount: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduleResult {
        if (nextRetryCount > MAX_START_RETRIES) {
            AlarmSettings(context).update { it.copy(armedTriggerAtMillis = 0L, isSnoozed = false) }
            return ScheduleResult.Error("Maximale Startversuche erreicht")
        }
        return scheduleExact(
            context = context,
            triggerAtMillis = nowMillis + START_RETRY_DELAY_MS,
            isSnooze = isSnooze,
            enablePreference = null,
            retryCount = nextRetryCount
        )
    }

    internal fun scheduleExact(
        context: Context,
        triggerAtMillis: Long,
        isSnooze: Boolean,
        enablePreference: Boolean?,
        retryCount: Int = 0
    ): ScheduleResult {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return ScheduleResult.Error("AlarmManager nicht verfügbar")
        val settings = AlarmSettings(context)

        if (!canScheduleExactAlarms(context)) {
            settings.update { state ->
                state.copy(
                    enabled = enablePreference ?: state.enabled,
                    armedTriggerAtMillis = 0L,
                    isSnoozed = false
                )
            }
            logIfUnlocked(
                context,
                "ALARM_PERMISSION_DENIED",
                "Berechtigung für exakte Wecker fehlt."
            )
            return ScheduleResult.PermissionDenied
        }

        val showIntent = PendingIntent.getActivity(
            context,
            REQ_ALARM_SHOW,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerPendingIntent = buildTriggerPendingIntent(
            context = context,
            isSnooze = isSnooze,
            retryCount = retryCount,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            alarmManager.setAlarmClock(info, triggerPendingIntent)
            settings.update { state ->
                state.copy(
                    enabled = enablePreference ?: state.enabled,
                    armedTriggerAtMillis = triggerAtMillis,
                    isSnoozed = isSnooze
                )
            }
            ScheduleResult.Scheduled(triggerAtMillis)
        } catch (se: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied while scheduling", se)
            settings.update { state ->
                state.copy(
                    enabled = enablePreference ?: state.enabled,
                    armedTriggerAtMillis = 0L,
                    isSnoozed = false
                )
            }
            logIfUnlocked(context, "ALARM_SECURITY_ERROR", "Wecker konnte nicht gestellt werden: ${se.message}", se)
            ScheduleResult.PermissionDenied
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule alarm", e)
            logIfUnlocked(context, "ALARM_SCHEDULE_ERROR", "Wecker konnte nicht gestellt werden: ${e.message}", e)
            ScheduleResult.Error(e.message ?: "Unbekannter Fehler")
        }
    }

    fun cancelArmed(context: Context, disablePreference: Boolean) {
        cancelSnoozeNotification(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val existing = PendingIntent.getBroadcast(
            context,
            REQ_ALARM_TRIGGER,
            Intent(context, AlarmTriggerReceiver::class.java).apply {
                action = ACTION_ALARM_TRIGGER
            },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager?.cancel(existing)
            existing.cancel()
        }
        AlarmSettings(context).update { state ->
            state.copy(
                enabled = if (disablePreference) false else state.enabled,
                armedTriggerAtMillis = 0L,
                isSnoozed = false
            )
        }
    }

    /**
     * Unified dismiss path for ringing and snoozed alarms (ROADMAP 2.2 & 2.3):
     * stops ringing, cancels any pending snooze/alarm trigger, removes snooze notification,
     * and ends the night recording. Keeps [AlarmState.enabled] unless [disablePreference] is true.
     */
    fun dismissActiveAlarm(context: Context, disablePreference: Boolean = false) {
        cancelArmed(context, disablePreference = disablePreference)
        if (AlarmRingingService.isRinging.value) {
            runCatching {
                context.stopService(Intent(context, AlarmRingingService::class.java))
            }
        }
        stopNightRecording(context)
    }

    internal fun stopNightRecording(context: Context) {
        if (!isUserUnlocked(context)) return
        try {
            // Stop unconditionally (even if the service is waiting for START_REDELIVER_INTENT).
            context.stopService(Intent(context, SnoreDetectionService::class.java))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop SnoreDetectionService on alarm dismiss", e)
        }
    }

    internal fun cancelSnoozeNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(AlarmRingingService.SNOOZE_NOTIFICATION_ID)
    }

    /**
     * Re-registers an armed alarm after device reboot, force-stop recovery, package update,
     * or clock/timezone change. Always refreshes [AlarmSettings.state].
     */
    fun restoreAfterBootOrTimeChange(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        recomputeWallClock: Boolean = false,
        zone: TimeZone = TimeZone.getDefault()
    ) {
        val settings = AlarmSettings(context)
        val state = settings.refresh()
        if (!state.isArmed) return

        val triggerAt = state.armedTriggerAtMillis
        // If a clock/timezone jump just stepped past a due alarm (within 15 min), ring instead of pushing to tomorrow.
        if (triggerAt <= nowMillis && nowMillis - triggerAt <= MISSED_WINDOW_MS) {
            startRingingOrRetry(context, isSnooze = state.isSnoozed, retryCount = 0, nowMillis = nowMillis)
            return
        }

        if (recomputeWallClock && !state.isSnoozed) {
            val nextTrigger = AlarmSettings.computeNextTriggerMillis(
                hour = state.hour,
                minute = state.minute,
                nowMillis = nowMillis,
                zone = zone
            )
            scheduleExact(context, nextTrigger, isSnooze = false, enablePreference = null)
            return
        }

        when {
            triggerAt > nowMillis -> {
                scheduleExact(context, triggerAt, isSnooze = state.isSnoozed, enablePreference = null)
            }
            else -> {
                // Stale one-time alarm while device was off for > 15 minutes.
                cancelArmed(context, disablePreference = false)
            }
        }
    }

    /**
     * Starts [AlarmRingingService]; if Android refuses (e.g. Android 15 20 s post-boot window),
     * reschedules a retry 30 s later so the one-time alarm is never lost.
     */
    internal fun startRingingOrRetry(
        context: Context,
        isSnooze: Boolean,
        retryCount: Int = 0,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        cancelSnoozeNotification(context)
        val intent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_START_RINGING
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_RETRY_COUNT, retryCount)
        }
        return try {
            serviceStarter(context, intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not start AlarmRingingService (retry=$retryCount); rescheduling", e)
            logIfUnlocked(
                context,
                "ALARM_RING_START_RETRY",
                "Wecker-Dienst abgelehnt (Versuch ${retryCount + 1}), neuer Versuch in 30 s: ${e.message}",
                e
            )
            scheduleStartRetry(context, isSnooze = isSnooze, nextRetryCount = retryCount + 1, nowMillis = nowMillis)
            false
        }
    }

    private fun buildTriggerPendingIntent(
        context: Context,
        isSnooze: Boolean,
        retryCount: Int,
        flags: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_RETRY_COUNT, retryCount)
        }
        return PendingIntent.getBroadcast(context, REQ_ALARM_TRIGGER, intent, flags)
    }

    private fun logIfUnlocked(
        context: Context,
        type: String,
        message: String,
        throwable: Throwable? = null
    ) {
        if (!isUserUnlocked(context)) return
        try {
            ErrorLogger.log(
                context = context.applicationContext ?: context,
                errorType = type,
                message = message,
                throwable = throwable,
                component = "AlarmScheduler"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Skipping ErrorLogger during locked/test state: ${e.message}")
        }
    }
}
