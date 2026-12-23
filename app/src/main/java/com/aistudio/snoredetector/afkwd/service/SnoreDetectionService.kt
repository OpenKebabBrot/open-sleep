package com.aistudio.snoredetector.afkwd.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.aistudio.snoredetector.afkwd.MainActivity
import com.aistudio.snoredetector.afkwd.audio.AudioInputDevice
import com.aistudio.snoredetector.afkwd.audio.AudioInputManager
import com.aistudio.snoredetector.afkwd.audio.MediaPlaybackDetector
import com.aistudio.snoredetector.afkwd.data.AppDatabase
import com.aistudio.snoredetector.afkwd.data.AudioRetentionManager
import com.aistudio.snoredetector.afkwd.data.ErrorLogger
import com.aistudio.snoredetector.afkwd.data.SnoreEvent
import com.aistudio.snoredetector.afkwd.data.SnoreRepository
import com.aistudio.snoredetector.afkwd.dsp.AmplitudePoint
import com.aistudio.snoredetector.afkwd.dsp.AnalysisResult
import com.aistudio.snoredetector.afkwd.dsp.DetectionConfig
import com.aistudio.snoredetector.afkwd.dsp.SnoreAnalyzer
import com.aistudio.snoredetector.afkwd.dsp.WavWriter
import com.aistudio.snoredetector.afkwd.sensor.ActigraphyCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground Service that continuously tracks breathing and snoring audio patterns in the background.
 * Optimized for up to 12 hours of offline operation.
 */
class SnoreDetectionService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    // Night and epoch writes. Not cancelled with serviceJob, so the last measurement and the
    // end of the night still reach the database when the service stops.
    private val writeJob = SupervisorJob()
    private val writeScope = CoroutineScope(Dispatchers.IO + writeJob)
    private var beginNightJob: Job? = null

    private var audioRecord: AudioRecord? = null
    private var acousticEchoCanceler: AcousticEchoCanceler? = null
    private var mediaPlaybackDetector: MediaPlaybackDetector? = null
    private val isRecording = AtomicBoolean(false)
    private var recordingJob: Job? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var repository: SnoreRepository
    private lateinit var actigraphyCollector: ActigraphyCollector
    private val snoreAnalyzer = SnoreAnalyzer()

    // Service parameters
    private var isSaveClipsEnabled: Boolean = true
    private var isNotifyOnSnoreEnabled: Boolean = false
    private var selectedAudioInputId: Int = -1
    private var selectedAudioInputName: String = ""
    private var currentConfig = DetectionConfig()
    private var startTimeMillis: Long = 0L // start of the night, 0 = no night begun

    companion object {
        private const val TAG = "SnoreService"

        /**
         * Picks the AudioRecord source for the target input.
         *
         * Bluetooth SCO microphones need VOICE_RECOGNITION to be routed reliably. All other inputs
         * use the raw MIC source, as in 1.0.0: VOICE_RECOGNITION applies device-specific gain and
         * voice tuning (often a low-frequency cut), which shifted dB readings by ~20 dB and
         * removed the low-frequency snoring energy the detector relies on (issues #9, #12).
         */
        fun selectAudioSource(isBluetoothTarget: Boolean): Int =
            if (isBluetoothTarget) MediaRecorder.AudioSource.VOICE_RECOGNITION else MediaRecorder.AudioSource.MIC

        const val NOTIFICATION_ID = 54321
        const val EVENT_NOTIFICATION_ID = 54322
        const val INTERRUPTED_NOTIFICATION_ID = 54323
        const val CHANNEL_ID = "snore_detector_service_channel"
        const val CHANNEL_EVENT_ID = "snore_detector_events_channel"

        // Duration of background operation limit: 12 Hours
        private const val LIMIT_DURATION_MS = 12 * 60 * 60 * 1000L

        // Upper bound for blocking the main thread while the last writes finish
        private const val FINISH_TIMEOUT_MS = 2_000L

        /** Start time identifying the night, so a redelivered intent resumes the same one. */
        const val EXTRA_NIGHT_START = "nightStartMillis"

        // Singleton Flows for real-time Dashboard UI consumption
        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning = _isServiceRunning.asStateFlow()

        private val _sessionStartTime = MutableStateFlow(0L)
        val sessionStartTime = _sessionStartTime.asStateFlow()

        private val _sessionEventCount = MutableStateFlow(0)
        val sessionEventCount = _sessionEventCount.asStateFlow()

        private val _liveAnalysis = MutableStateFlow<AnalysisResult?>(null)
        val liveAnalysis = _liveAnalysis.asStateFlow()

        private val _isCurrentlySnoring = MutableStateFlow(false)
        val isCurrentlySnoring = _isCurrentlySnoring.asStateFlow()

        private val _currentSessionData = MutableStateFlow<List<AmplitudePoint>>(emptyList())
        val currentSessionData = _currentSessionData.asStateFlow()

        fun clearSessionData() {
            _currentSessionData.value = emptyList()
        }

        private val _configuredInputDeviceName = MutableStateFlow(AudioInputDevice.PHONE_MIC.name)
        val configuredInputDeviceName = _configuredInputDeviceName.asStateFlow()

        private val _activeInputDeviceName = MutableStateFlow(AudioInputDevice.PHONE_MIC.name)
        val activeInputDeviceName = _activeInputDeviceName.asStateFlow()

        private val _isFallbackActive = MutableStateFlow(false)
        val isFallbackActive = _isFallbackActive.asStateFlow()

        private val _isMediaPlaying = MutableStateFlow(false)
        val isMediaPlaying = _isMediaPlaying.asStateFlow()

        private val _isDetectionSuspendedForMedia = MutableStateFlow(false)
        val isDetectionSuspendedForMedia = _isDetectionSuspendedForMedia.asStateFlow()

        private val _serviceError = MutableStateFlow<String?>(null)
        val serviceError = _serviceError.asStateFlow()

        /**
         * Helper command to easily stop the service externally.
         */
        const val ACTION_STOP_SERVICE = "com.example.service.ACTION_STOP_SERVICE"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        
        // Initialize local Room repository
        val database = AppDatabase.getDatabase(applicationContext)
        repository = SnoreRepository(
            database.snoreDao(), database.errorLogDao(), database.movementDao(), database.nightDao()
        )

        // Actigraphy collector (movement) for sleep/wake staging. No extra permission needed.
        actigraphyCollector = ActigraphyCollector(applicationContext)

        // Acquire WakeLock to hold CPU running continuously overnight
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SnoreDetector::WakeLock").apply {
            setReferenceCounted(false)
            acquire(LIMIT_DURATION_MS)
        }
        
        _isServiceRunning.value = true
        _serviceError.value = null
        _sessionEventCount.value = 0

        // Initialize and start monitoring system media playback
        mediaPlaybackDetector = MediaPlaybackDetector(applicationContext) { isPlaying ->
            Log.d(TAG, "System media playback change observed: isPlaying=$isPlaying")
        }.also { detector ->
            detector.startMonitoring()
            serviceScope.launch {
                detector.isMediaPlaying.collect { isPlaying ->
                    _isMediaPlaying.value = isPlaying
                    val isSuspended = isPlaying && currentConfig.ignoreDuringMediaPlayback
                    _isDetectionSuspendedForMedia.value = isSuspended
                    if (isRecording.get()) {
                        if (isSuspended) {
                            updateNotification("Medienwiedergabe läuft – Schnarcherkennung pausiert")
                        } else if (!_isCurrentlySnoring.value) {
                            updateNotification("Nacht wird aufgezeichnet")
                        }
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SERVICE) {
            Log.d(TAG, "Stop command received via action")
            stopSelf()
            return START_NOT_STICKY
        }

        Log.d(TAG, "Service starting with onStartCommand")
        
        // Parse configurations passed from VM/UI
        intent?.let {
            isSaveClipsEnabled = it.getBooleanExtra("saveAudioClips", true)
            isNotifyOnSnoreEnabled = it.getBooleanExtra("notifyOnSnore", false)
            selectedAudioInputId = it.getIntExtra("audioInputId", -1)
            selectedAudioInputName = it.getStringExtra("audioInputName") ?: ""
            
            currentConfig = DetectionConfig(
                useRms = true, // Amplitude dB criterion is mandatory and always enabled
                useZcr = it.getBooleanExtra("useZcr", true),
                useBandEnergy = it.getBooleanExtra("useBandEnergy", true),
                useLowFreqRatio = it.getBooleanExtra("useLowFreqRatio", true),
                rmsDbThreshold = it.getFloatExtra("rmsDbThreshold", 55.0f),
                zcrThreshold = it.getFloatExtra("zcrThreshold", 0.15f),
                bandEnergyThreshold = it.getFloatExtra("bandEnergyThreshold", 0.015f),
                lowFreqRatioThreshold = it.getFloatExtra("lowFreqRatioThreshold", 0.65f),
                minDurationSeconds = it.getFloatExtra("minDurationSeconds", 1.0f),
                ignoreDuringMediaPlayback = it.getBooleanExtra("ignoreDuringMediaPlayback", true)
            )

            // If audio capture is already running and the selected device configuration changed, restart capture with new hardware routing
            val newConfiguredName = if (selectedAudioInputName.isNotBlank()) selectedAudioInputName else AudioInputDevice.PHONE_MIC.name
            if (isRecording.get() && _configuredInputDeviceName.value != newConfiguredName) {
                Log.i(TAG, "Input device selection changed while recording (from \"${_configuredInputDeviceName.value}\" to \"$newConfiguredName\"). Re-routing audio capture...")
                stopAudioCapture()
            }
        }

        // Setup Foreground Notification Channel and start foreground
        createNotificationChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification("Nacht wird aufgezeichnet"))
        } catch (e: Exception) {
            // Android may refuse a microphone service restarted from the background.
            val errorStr = "Messung konnte nicht gestartet werden. Bitte die App öffnen und neu starten."
            _serviceError.value = errorStr
            ErrorLogger.log(
                context = applicationContext,
                errorType = "FOREGROUND_START_ERROR",
                message = errorStr,
                throwable = e,
                component = "Service"
            )
            if (startTimeMillis == 0L) {
                sendEventNotification(
                    INTERRUPTED_NOTIFICATION_ID,
                    "Aufzeichnung abgebrochen",
                    "Zum Fortsetzen tippen und „Schlafen gehen“ drücken."
                )
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (startTimeMillis == 0L) {
            val now = System.currentTimeMillis()
            val nightStart = intent?.getLongExtra(EXTRA_NIGHT_START, now) ?: now
            if (now - nightStart >= LIMIT_DURATION_MS) {
                Log.i(TAG, "Redelivered night is past the 12-hour limit; not resuming")
                stopSelf()
                return START_NOT_STICKY
            }
            beginNight(nightStart)
        }

        // Start real-time audio capturing & analysis
        startAudioCapture()

        // Start movement (actigraphy) collection alongside audio
        startActigraphy()

        return START_REDELIVER_INTENT
    }

    /** Runs once per service instance, however often onStartCommand is called. */
    private fun beginNight(nightStart: Long) {
        startTimeMillis = nightStart
        _sessionStartTime.value = nightStart

        beginNightJob = writeScope.launch {
            try {
                repository.beginNight(nightStart)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to begin night", e)
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "NIGHT_SAVE_ERROR",
                    message = "Beginn der Nacht konnte nicht gespeichert werden: ${e.message}",
                    throwable = e,
                    component = "Service"
                )
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            AudioRetentionManager.purge(applicationContext, AppDatabase.getDatabase(applicationContext).snoreDao())
        }

        // Setup automatic 12-hour timeout monitor
        serviceScope.launch {
            while (isActive) {
                delay(30000) // check every 30 seconds
                val elapsed = System.currentTimeMillis() - startTimeMillis
                if (elapsed >= LIMIT_DURATION_MS) {
                    Log.d(TAG, "12-hour recording limit reached. Stopping automatically.")
                    stopSelf()
                    break
                }
            }
        }
    }

    /**
     * Waits (bounded) until the final snore event, the last epoch and the end of the night are
     * stored. After the timeout the writes continue in [writeScope]; if the process dies first,
     * the next start closes the night at its last measurement.
     */
    private fun finishNight(captureJob: Job?) {
        val nightStart = startTimeMillis
        val nightEnd = System.currentTimeMillis()
        writeScope.launch {
            captureJob?.join()
            beginNightJob?.join()
            if (nightStart > 0L) {
                try {
                    repository.endNight(nightStart, nightEnd)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to end night", e)
                }
            }
        }
        writeJob.complete()
        val finished = runBlocking { withTimeoutOrNull(FINISH_TIMEOUT_MS) { writeJob.join() } }
        if (finished == null) Log.w(TAG, "Final writes still running after $FINISH_TIMEOUT_MS ms")
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    /**
     * Set up and start the AudioRecord mic-capturing loop on dispatch thread.
     */
    private fun startAudioCapture() {
        if (isRecording.getAndSet(true)) {
            Log.d(TAG, "Capture already active")
            return
        }

        recordingJob = serviceScope.launch(Dispatchers.Default) {
            val sampleRate = 16000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT

            val configuredName = if (selectedAudioInputName.isNotBlank()) selectedAudioInputName else AudioInputDevice.PHONE_MIC.name
            _configuredInputDeviceName.value = configuredName

            // Resolve target device to determine if Bluetooth communication routing is needed
            val targetDeviceInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioInputManager.findMatchingDeviceInfo(this@SnoreDetectionService, selectedAudioInputId, selectedAudioInputName)
                    ?: AudioInputManager.getBuiltInMicrophoneDeviceInfo(this@SnoreDetectionService)
            } else null

            val isBluetoothTarget = targetDeviceInfo != null && AudioInputManager.isBluetoothType(targetDeviceInfo.type)

            // Setup or clear Bluetooth communication routing (SCO / communication device)
            if (isBluetoothTarget) {
                Log.i(TAG, "Target is Bluetooth input (\"${targetDeviceInfo?.productName}\"). Activating Bluetooth communication routing...")
                AudioInputManager.enableBluetoothCommunicationRouting(applicationContext, targetDeviceInfo)
            } else {
                Log.i(TAG, "Target is Non-Bluetooth input ($configuredName). Ensuring Bluetooth communication routing is cleared...")
                AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)
            }

            // Select AudioSource: VOICE_RECOGNITION for Bluetooth SCO microphones, MIC for built-in/USB/wired.
            // Falls back to MIC if VOICE_RECOGNITION is unsupported by custom hardware.
            val audioSource = selectAudioSource(isBluetoothTarget)

            val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
                val errorStr = "Mikrofonaufnahme wird von diesem Gerät nicht unterstützt"
                _serviceError.value = errorStr
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "AUDIO_BUFFER_ERROR",
                    message = errorStr,
                    component = "AudioRecord",
                    additionalDiagnostics = mapOf(
                        "SampleRate" to sampleRate.toString(),
                        "MinBufferSize" to minBufferSize.toString()
                    )
                )
                _isServiceRunning.value = false
                AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)
                stopSelf()
                return@launch
            }

            // Ensure buffer size is larger than processing window
            val finalBufferSize = (minBufferSize * 2).coerceAtLeast(4096)

            var record: AudioRecord? = null
            try {
                record = AudioRecord(
                    audioSource,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    finalBufferSize
                )
            } catch (e: SecurityException) {
                val errorStr = "Mikrofon-Berechtigung fehlt"
                _serviceError.value = errorStr
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "PERMISSION_DENIED",
                    message = errorStr,
                    throwable = e,
                    component = "Service"
                )
                _isServiceRunning.value = false
                AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)
                stopSelf()
                return@launch
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize AudioRecord with audioSource=$audioSource", e)
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "AUDIO_RECORD_INIT_ERROR",
                    message = "Mikrofon konnte mit Quelle $audioSource nicht geöffnet werden: ${e.message}",
                    throwable = e,
                    component = "AudioRecord",
                    additionalDiagnostics = mapOf("AudioSource" to audioSource.toString())
                )
                // Fallback to standard MIC audio source if VOICE_RECOGNITION initialization fails
                if (audioSource != MediaRecorder.AudioSource.MIC) {
                    try {
                        record = AudioRecord(
                            MediaRecorder.AudioSource.MIC,
                            sampleRate,
                            channelConfig,
                            audioFormat,
                            finalBufferSize
                        )
                    } catch (e2: Exception) {
                        Log.e(TAG, "Failed fallback AudioRecord initialization", e2)
                        ErrorLogger.log(
                            context = applicationContext,
                            errorType = "AUDIO_RECORD_FALLBACK_ERROR",
                            message = "Mikrofon konnte auch mit der Standardquelle nicht geöffnet werden: ${e2.message}",
                            throwable = e2,
                            component = "AudioRecord"
                        )
                    }
                }
            }

            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                val errorStr = "Mikrofon konnte nicht gestartet werden. Vielleicht ist es gerade belegt."
                _serviceError.value = errorStr
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "AUDIO_HARDWARE_BUSY",
                    message = errorStr,
                    component = "AudioRecord",
                    additionalDiagnostics = mapOf(
                        "ConfiguredInput" to _configuredInputDeviceName.value,
                        "RecordState" to (record?.state?.toString() ?: "null")
                    )
                )
                try { record?.release() } catch (_: Exception) {}
                _isServiceRunning.value = false
                AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)
                stopSelf()
                return@launch
            }

            audioRecord = record

            // Attach AcousticEchoCanceler to prevent USB/speaker loopback bleed.
            // No NoiseSuppressor: it is tuned for speech and filters out steady low-frequency snoring.
            attachAudioEffects(record.audioSessionId)

            // Apply user's selected input device routing
            applyPreferredAudioDevice(record, selectedAudioInputId, selectedAudioInputName, targetDeviceInfo)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    record.addOnRoutingChangedListener({ routedRecord ->
                        val currentRecord = routedRecord as? AudioRecord
                        val routed = currentRecord?.routedDevice
                        val eval = AudioInputManager.evaluateAudioRouting(
                            configuredId = selectedAudioInputId,
                            configuredName = selectedAudioInputName,
                            routedDevice = routed
                        )
                        val addressStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && routed != null) routed.address ?: "N/A" else "N/A"
                        Log.i(
                            TAG,
                            """
                            |=== AudioRecord OnRoutingChanged ===
                            | Configured input: ${eval.configuredDisplayName}
                            | Actual routed input: ${routed?.productName ?: "N/A"} (id=${routed?.id ?: "N/A"}, type=${routed?.type ?: "N/A"}, address=$addressStr)
                            | Active UI input: ${eval.activeDisplayName} (Fallback: ${eval.isFallback})
                            | AudioRecord State: ${currentRecord?.state}, RecordingState: ${currentRecord?.recordingState}
                            |===================================
                            """.trimMargin()
                        )
                        _configuredInputDeviceName.value = eval.configuredDisplayName
                        _activeInputDeviceName.value = eval.activeDisplayName
                        _isFallbackActive.value = eval.isFallback
                    }, null)
                } catch (e: Exception) {
                    Log.w(TAG, "RoutingChangedListener not supported: ${e.message}")
                }
            }

            try {
                record.startRecording()
            } catch (e: Exception) {
                val errorStr = "Das Mikrofon wird von einer anderen App verwendet."
                _serviceError.value = errorStr
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "AUDIO_LOCK_ERROR",
                    message = errorStr,
                    throwable = e,
                    component = "AudioRecord"
                )
                try { record.release() } catch (_: Exception) {}
                audioRecord = null
                _isServiceRunning.value = false
                AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)
                stopSelf()
                return@launch
            }

            // Log verified routing diagnostics immediately after startRecording
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val preferred = record.preferredDevice
                val routed = record.routedDevice
                val eval = AudioInputManager.evaluateAudioRouting(
                    configuredId = selectedAudioInputId,
                    configuredName = selectedAudioInputName,
                    routedDevice = routed ?: preferred ?: targetDeviceInfo
                )

                Log.i(
                    TAG,
                    """
                    |======================================================
                    | Recording Started - Audio Routing Diagnostics
                    | Configured input: ${eval.configuredDisplayName}
                    | Preferred device: ${preferred?.productName} (id=${preferred?.id ?: "null"})
                    | Actual routed device: ${routed?.productName} (id=${routed?.id ?: "pending"})
                    | Active UI Device Name: ${eval.activeDisplayName} (Fallback: ${eval.isFallback})
                    | AudioRecord State: ${record.state}, RecordingState: ${record.recordingState}
                    |======================================================
                    """.trimMargin()
                )
                _configuredInputDeviceName.value = eval.configuredDisplayName
                _activeInputDeviceName.value = eval.activeDisplayName
                _isFallbackActive.value = eval.isFallback
            }

            Log.d(TAG, "AudioRecord started successfully with audioSource=$audioSource")
            
            // Temporary timeline accumulation trackers
            var timelineTimer = 0L
            val accumulatedTimelinePoints = mutableListOf<AmplitudePoint>()
            _currentSessionData.value = emptyList() // clear previous session data

            // Snore state machine variables
            var isSnoringActive = false
            var snoreStartTime = 0L
            var snoreLastDetectedTime = 0L
            var hasNotifiedForCurrentEvent = false
            val snoreAudioBuffer = mutableListOf<ShortArray>()
            
            // To compute average values of parameters over a single unified snoring incident:
            var snoreSumDb = 0.0f
            var snoreSumZcr = 0.0f
            var snoreSumBandEnergy = 0.0f
            var snoreSumLowFreqRatio = 0.0f
            var snoreMaxRms = 0.0f
            var snoreBlocksCount = 0

            // Pre-allocate reading buffer (N=1024 samples)
            val audioBuffer = ShortArray(1024)

            // Diagnostic logging counters for non-zero audio verification
            var diagnosticFrameCount = 0
            var consecutiveZeroFrames = 0
            var lastPlaybackPollMillis = 0L

            try {
                while (isActive && isRecording.get()) {
                    val readResult = try {
                        record.read(audioBuffer, 0, audioBuffer.size)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error reading audio buffer", e)
                        -1
                    }

                    if (!isRecording.get() || !isActive) break

                    if (readResult <= 0) {
                        delay(10)
                        continue
                    }

                    val currentMillis = System.currentTimeMillis()

                    // If media is currently marked as playing, periodically poll system playback state (every ~350ms)
                    // This provides a fallback to ensure immediate resumption if a player sleep timer or background stream finished
                    if (currentConfig.ignoreDuringMediaPlayback && _isMediaPlaying.value) {
                        if (currentMillis - lastPlaybackPollMillis >= 350L) {
                            lastPlaybackPollMillis = currentMillis
                            mediaPlaybackDetector?.checkCurrentPlaybackState()
                        }
                    }

                    // Inspect PCM samples for non-zero audio content
                    var maxAbsSample = 0
                    var hasNonZeroAudio = false
                    for (i in 0 until readResult) {
                        val abs = kotlin.math.abs(audioBuffer[i].toInt())
                        if (abs > maxAbsSample) maxAbsSample = abs
                        if (audioBuffer[i].toInt() != 0) hasNonZeroAudio = true
                    }

                    if (hasNonZeroAudio) {
                        consecutiveZeroFrames = 0
                    } else {
                        consecutiveZeroFrames++
                    }

                    val frameSamples = audioBuffer.copyOf(readResult)
                    
                    // Run signal processing algorithms
                    val result = snoreAnalyzer.analyze(frameSamples, currentConfig)

                    // Evaluate active media playback coexistence
                    val isMediaActive = currentConfig.ignoreDuringMediaPlayback && _isMediaPlaying.value
                    _isDetectionSuspendedForMedia.value = isMediaActive

                    // If media playback is active, prevent snoring triggers while keeping live decibel metering active
                    val effectiveIsSnoring = if (isMediaActive) false else result.isSnoring
                    val effectiveResult = if (isMediaActive) result.copy(isSnoring = false) else result

                    // Post real-time analytics to dashboard flow
                    _liveAnalysis.value = effectiveResult

                    // If media suddenly became active while in the middle of accumulating a snore, safely reset state
                    if (isMediaActive && isSnoringActive) {
                        isSnoringActive = false
                        hasNotifiedForCurrentEvent = false
                        snoreAudioBuffer.clear()
                        _isCurrentlySnoring.value = false
                        updateNotification("Medienwiedergabe läuft – Schnarcherkennung pausiert")
                    }

                    // Diagnostic logging every ~5 seconds (~75 frames)
                    diagnosticFrameCount++
                    if (diagnosticFrameCount % 78 == 0) {
                        val routed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) record.routedDevice else null
                        val routedName = routed?.productName?.takeIf { it.isNotBlank() }?.toString()
                            ?: routed?.let { AudioInputManager.getDeviceTypeName(it.type) }
                            ?: _activeInputDeviceName.value
                        Log.i(
                            TAG,
                            """
                            |--- [Audio Stream Health Diagnostics] ---
                            | Configured: ${_configuredInputDeviceName.value}
                            | Active Routed: $routedName (type=${routed?.type ?: "N/A"})
                            | Audio Source: $audioSource, Samples Read: $readResult
                            | Max Amplitude: $maxAbsSample, RMS dB: ${String.format(Locale.US, "%.1f", result.db)}
                            | Non-Zero Audio: $hasNonZeroAudio (Zero streak: $consecutiveZeroFrames frames)
                            | Media Playing: ${_isMediaPlaying.value} (Detection Suspended: $isMediaActive)
                            | Snoring State: effectiveIsSnoring=$effectiveIsSnoring (raw=${result.isSnoring})
                            | AEC Active: ${acousticEchoCanceler?.enabled ?: false}
                            |------------------------------------------
                            """.trimMargin()
                        )
                    }

                    // Aggregate timelines mapping sample dB
                    if (currentMillis - timelineTimer >= 500L) {
                        timelineTimer = currentMillis
                        val point = AmplitudePoint(
                            dbValue = result.db,
                            isSnore = effectiveIsSnoring,
                            timestamp = currentMillis
                        )
                        accumulatedTimelinePoints.add(point)
                        if (accumulatedTimelinePoints.size > 25000) {
                            accumulatedTimelinePoints.removeAt(0)
                        }
                        _currentSessionData.value = ArrayList(accumulatedTimelinePoints)
                    }

                    // --- SNORE DETECTOR DEBOUNCE STATE MACHINE ---
                    if (effectiveIsSnoring) {
                            if (!isSnoringActive) {
                                isSnoringActive = true
                                snoreStartTime = currentMillis
                                hasNotifiedForCurrentEvent = false
                                snoreAudioBuffer.clear()
                                
                                snoreSumDb = 0.0f
                                snoreSumZcr = 0.0f
                                snoreSumBandEnergy = 0.0f
                                snoreSumLowFreqRatio = 0.0f
                                snoreMaxRms = 0.0f
                                snoreBlocksCount = 0
                                
                                _isCurrentlySnoring.value = true
                                updateNotification("Schnarchen erkannt")
                            }

                            // Trigger real-time notification immediately when continuous duration meets minDurationSeconds
                            if (!hasNotifiedForCurrentEvent) {
                                val activeDurationMs = currentMillis - snoreStartTime
                                val targetDurationMs = (currentConfig.minDurationSeconds * 1000L).toLong()
                                if (activeDurationMs >= targetDurationMs) {
                                    hasNotifiedForCurrentEvent = true
                                    if (isNotifyOnSnoreEnabled) {
                                        sendSnoreEventNotification()
                                    }
                                }
                            }

                            if (snoreAudioBuffer.size < 187) {
                                snoreAudioBuffer.add(frameSamples)
                            }

                            snoreSumDb += result.db
                            snoreSumZcr += result.zcr
                            snoreSumBandEnergy += result.bandEnergy
                            snoreSumLowFreqRatio += result.lowFreqEnergyRatio
                            snoreMaxRms = snoreMaxRms.coerceAtLeast(result.rms)
                            snoreBlocksCount++

                            snoreLastDetectedTime = currentMillis

                        } else {
                            if (isSnoringActive) {
                                val elapsedSilenceMs = currentMillis - snoreLastDetectedTime
                                
                                if (elapsedSilenceMs >= 2500L) {
                                    val durationSec = (snoreLastDetectedTime - snoreStartTime) / 1000.0
                                    
                                    if (durationSec >= currentConfig.minDurationSeconds && snoreBlocksCount > 0) {
                                        val avgDb = snoreSumDb / snoreBlocksCount
                                        val avgZcr = snoreSumZcr / snoreBlocksCount
                                        val avgBand = snoreSumBandEnergy / snoreBlocksCount
                                        val avgLowFreq = snoreSumLowFreqRatio / snoreBlocksCount

                                        var savedAudioPath: String? = null
                                        
                                        if (isSaveClipsEnabled && snoreAudioBuffer.isNotEmpty()) {
                                            try {
                                                val dir = AudioRetentionManager.clipDir(applicationContext)
                                                if (!dir.exists()) dir.mkdirs()
                                                
                                                val clipFile = File(dir, "snore_${snoreStartTime}.wav")
                                                WavWriter.saveWavFile(clipFile, sampleRate, snoreAudioBuffer)
                                                savedAudioPath = clipFile.absolutePath
                                            } catch (e: Exception) {
                                                Log.e(TAG, "WAV write failed", e)
                                                ErrorLogger.log(
                                                    context = applicationContext,
                                                    errorType = "AUDIO_CLIP_SAVE_ERROR",
                                                    message = "Schnarch-Clip konnte nicht gespeichert werden: ${e.message}",
                                                    throwable = e,
                                                    component = "WavWriter",
                                                    additionalDiagnostics = mapOf("ClipStartTime" to snoreStartTime.toString())
                                                )
                                            }
                                        }

                                        val event = SnoreEvent(
                                            timestamp = snoreStartTime,
                                            durationSeconds = durationSec,
                                            maxDb = avgDb,
                                            maxRms = snoreMaxRms,
                                            meanZcr = avgZcr,
                                            meanBandEnergy = avgBand,
                                            meanLowFreqRatio = avgLowFreq,
                                            audioFilePath = savedAudioPath
                                        )
                                        
                                        // Not cancellable: the clip is already on disk and needs its row.
                                        withContext(NonCancellable) { saveSnoreEvent(event) }
                                    }

                                    isSnoringActive = false
                                    hasNotifiedForCurrentEvent = false
                                    snoreAudioBuffer.clear()
                                    _isCurrentlySnoring.value = false
                                    updateNotification("Nacht wird aufgezeichnet")
                                } else {
                                    if (snoreAudioBuffer.size < 187) {
                                        snoreAudioBuffer.add(frameSamples)
                                    }
                                }
                            }
                        }
                }
            } finally {
                if (isSnoringActive && snoreBlocksCount > 0) {
                    val durationSec = (snoreLastDetectedTime - snoreStartTime) / 1000.0
                    if (durationSec >= currentConfig.minDurationSeconds) {
                        val avgDb = snoreSumDb / snoreBlocksCount
                        val avgZcr = snoreSumZcr / snoreBlocksCount
                        val avgBand = snoreSumBandEnergy / snoreBlocksCount
                        val avgLowFreq = snoreSumLowFreqRatio / snoreBlocksCount

                        var savedAudioPath: String? = null
                        if (isSaveClipsEnabled && snoreAudioBuffer.isNotEmpty()) {
                            try {
                                val dir = AudioRetentionManager.clipDir(applicationContext)
                                if (!dir.exists()) dir.mkdirs()
                                val clipFile = File(dir, "snore_${snoreStartTime}.wav")
                                WavWriter.saveWavFile(clipFile, sampleRate, snoreAudioBuffer)
                                savedAudioPath = clipFile.absolutePath
                            } catch (e: Exception) {
                                Log.e(TAG, "WAV write failed", e)
                                ErrorLogger.log(
                                    context = applicationContext,
                                    errorType = "AUDIO_CLIP_SAVE_ERROR",
                                    message = "Letzter Schnarch-Clip konnte nicht gespeichert werden: ${e.message}",
                                    throwable = e,
                                    component = "WavWriter",
                                    additionalDiagnostics = mapOf("ClipStartTime" to snoreStartTime.toString())
                                )
                            }
                        }

                        val event = SnoreEvent(
                            timestamp = snoreStartTime,
                            durationSeconds = durationSec,
                            maxDb = avgDb,
                            maxRms = snoreMaxRms,
                            meanZcr = avgZcr,
                            meanBandEnergy = avgBand,
                            meanLowFreqRatio = avgLowFreq,
                            audioFilePath = savedAudioPath
                        )
                        withContext(NonCancellable) { saveSnoreEvent(event) }
                    }
                }

                releaseAudioEffects()
                try {
                    if (record.state == AudioRecord.STATE_INITIALIZED) {
                        record.stop()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping AudioRecord in finally", e)
                }
                try {
                    record.release()
                } catch (e: Exception) {
                    Log.e(TAG, "Error releasing AudioRecord in finally", e)
                }
                if (audioRecord == record) {
                    audioRecord = null
                }
                Log.d(TAG, "Record thread loop finished & hardware released safely")
            }
        }
    }

    private suspend fun saveSnoreEvent(event: SnoreEvent) {
        try {
            val rowId = repository.insertEvent(event)
            Log.d(TAG, "SnoreEvent saved. DB Row ID: $rowId")
            _sessionEventCount.value = _sessionEventCount.value + 1
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save snore event", e)
        }
    }

    private fun attachAudioEffects(audioSessionId: Int) {
        releaseAudioEffects()
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                acousticEchoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "AcousticEchoCanceler enabled on audioSessionId $audioSessionId (success=${acousticEchoCanceler?.enabled})")
            } else {
                Log.d(TAG, "AcousticEchoCanceler is not supported on this device/HAL")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize AcousticEchoCanceler on audioSessionId $audioSessionId: ${e.message}")
        }
    }

    private fun releaseAudioEffects() {
        try {
            acousticEchoCanceler?.apply {
                enabled = false
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AcousticEchoCanceler: ${e.message}")
        }
        acousticEchoCanceler = null
    }

    private fun stopAudioCaptureInternal() {
        releaseAudioEffects()
        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AudioRecord in internal stop", e)
        }
        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AudioRecord in internal stop", e)
        }
        audioRecord = null
        recordingJob?.cancel()
        recordingJob = null
    }

    private fun stopAudioCapture() {
        if (!isRecording.getAndSet(false)) return
        stopAudioCaptureInternal()
        AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    /**
     * Send an immediate Android notification when a snoring incident is confirmed.
     * Delivered on a dedicated high-priority channel suitable for notification-forwarding tools (e.g. Gadgetbridge).
     */
    private fun sendSnoreEventNotification() =
        sendEventNotification(EVENT_NOTIFICATION_ID, "Schnarchen erkannt", "Es wurde ein Schnarch-Ereignis erkannt.")

    private fun sendEventNotification(id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "POST_NOTIFICATIONS permission not granted; skipping event notification")
                return
            }
        }

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_EVENT_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
    }

    private fun buildNotification(text: String): Notification {
        val stopIntent = Intent(this, SnoreDetectionService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mainIntent = Intent(this, MainActivity::class.java)
        val mainPendingIntent = PendingIntent.getActivity(
            this, 0, mainIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("open-sleep läuft")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(mainPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Aufgewacht", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Foreground Service Channel (Low importance, persistent)
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Nachtaufzeichnung",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Zeigt, dass die Nacht aufgezeichnet wird"
            }
            manager.createNotificationChannel(serviceChannel)

            // Real-Time Snoring Event Alerts Channel (High importance, forwardable to companion smartwatches)
            val eventChannel = NotificationChannel(
                CHANNEL_EVENT_ID,
                "Schnarch-Hinweise",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Sofortiger Hinweis, wenn Schnarchen erkannt wurde"
                enableVibration(true)
            }
            manager.createNotificationChannel(eventChannel)
        }
    }

    /**
     * Apply preferred audio input device to AudioRecord without affecting media audio routing or audio focus.
     */
    private fun applyPreferredAudioDevice(
        record: AudioRecord,
        deviceId: Int,
        deviceName: String,
        resolvedTarget: AudioDeviceInfo? = null
    ): Boolean {
        val configuredName = if (deviceName.isNotBlank()) deviceName else AudioInputDevice.PHONE_MIC.name
        _configuredInputDeviceName.value = configuredName

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val targetDevice = resolvedTarget
                ?: AudioInputManager.findMatchingDeviceInfo(this, deviceId, deviceName)
                ?: AudioInputManager.getBuiltInMicrophoneDeviceInfo(this)

            if (targetDevice != null) {
                try {
                    val addressStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) targetDevice.address ?: "N/A" else "N/A"
                    val setOk = record.setPreferredDevice(targetDevice)
                    val activePreferred = record.preferredDevice
                    val currentRouted = record.routedDevice

                    val eval = AudioInputManager.evaluateAudioRouting(
                        configuredId = deviceId,
                        configuredName = deviceName,
                        routedDevice = currentRouted ?: activePreferred ?: targetDevice
                    )

                    val channelCountsStr = targetDevice.channelCounts.let { if (it.isEmpty()) "Standard/All" else it.joinToString(", ") }
                    val sampleRatesStr = targetDevice.sampleRates.let { if (it.isEmpty()) "Standard/Resampled" else it.joinToString(", ") { r -> "${r}Hz" } }
                    val encodingsStr = targetDevice.encodings.let { if (it.isEmpty()) "Standard/PCM16" else it.joinToString(", ") }

                    Log.i(
                        TAG,
                        """
                        |=== [Audio Input Device Inspection & Configuration] ===
                        |  * Configured input: ${eval.configuredDisplayName}
                        |  * Target Device ID: ${targetDevice.id}
                        |  * Target Type: ${targetDevice.type} (${AudioInputManager.getDeviceTypeName(targetDevice.type)})
                        |  * Target Product Name: "${targetDevice.productName}"
                        |  * Target Address: $addressStr
                        |  * Supported Channel Counts: [$channelCountsStr]
                        |  * Supported Sample Rates: [$sampleRatesStr]
                        |  * Supported Encodings: [$encodingsStr]
                        |  * Preferred Device Set Result: $setOk
                        |  * AudioRecord.getPreferredDevice(): "${activePreferred?.productName}" (id=${activePreferred?.id ?: "null"})
                        |  * AudioRecord.getRoutedDevice(): "${currentRouted?.productName}" (id=${currentRouted?.id ?: "pending"})
                        |  * AudioRecord.getState(): ${record.state} (STATE_INITIALIZED=${AudioRecord.STATE_INITIALIZED})
                        |  * AudioRecord.getRecordingState(): ${record.recordingState} (RECORDSTATE_RECORDING=${AudioRecord.RECORDSTATE_RECORDING})
                        |  * Active UI Device Name: ${eval.activeDisplayName} (Fallback: ${eval.isFallback})
                        |======================================================
                        """.trimMargin()
                    )

                    _configuredInputDeviceName.value = eval.configuredDisplayName
                    _activeInputDeviceName.value = eval.activeDisplayName
                    _isFallbackActive.value = eval.isFallback
                    return setOk
                } catch (e: Exception) {
                    Log.e(TAG, "Error setting preferred audio device to target", e)
                    val eval = AudioInputManager.evaluateAudioRouting(deviceId, deviceName, null)
                    _configuredInputDeviceName.value = eval.configuredDisplayName
                    _activeInputDeviceName.value = eval.activeDisplayName
                    _isFallbackActive.value = eval.isFallback
                    return false
                }
            } else {
                Log.w(TAG, "No valid AudioDeviceInfo found; keeping Phone Microphone")
                val eval = AudioInputManager.evaluateAudioRouting(deviceId, deviceName, null)
                _configuredInputDeviceName.value = eval.configuredDisplayName
                _activeInputDeviceName.value = eval.activeDisplayName
                _isFallbackActive.value = eval.isFallback
                return false
            }
        } else {
            val eval = AudioInputManager.evaluateAudioRouting(deviceId, deviceName, null)
            _configuredInputDeviceName.value = eval.configuredDisplayName
            _activeInputDeviceName.value = eval.activeDisplayName
            _isFallbackActive.value = eval.isFallback
            return false
        }
    }

    /**
     * Starts movement (actigraphy) collection and persists one epoch per 30 s locally.
     * No extra permission is required for the raw accelerometer.
     */
    private fun startActigraphy() {
        try {
            if (!this::actigraphyCollector.isInitialized) return
            val started = actigraphyCollector.start { epoch ->
                writeScope.launch {
                    try {
                        repository.insertMovementEpoch(epoch)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to persist movement epoch", e)
                    }
                }
            }
            if (!started) {
                ErrorLogger.log(
                    context = applicationContext,
                    errorType = "MOVEMENT_SENSOR_ERROR",
                    message = "Bewegungssensor konnte nicht gestartet werden. Für diese Nacht fehlt die Schlafschätzung.",
                    component = "ActigraphyCollector"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start actigraphy", e)
        }
    }

    private fun stopActigraphy() {
        try {
            if (this::actigraphyCollector.isInitialized) actigraphyCollector.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop actigraphy", e)
        }
    }

    override fun onDestroy() {
        Log.d(TAG, "Service being destroyed")
        mediaPlaybackDetector?.stopMonitoring()
        mediaPlaybackDetector = null
        val captureJob = recordingJob
        stopActigraphy()
        stopAudioCapture()
        releaseAudioEffects()
        AudioInputManager.disableBluetoothCommunicationRouting(applicationContext)

        finishNight(captureJob)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }

        serviceJob.cancel()
        
        // Release WakeLock safely
        try {
            wakeLock?.apply {
                if (isHeld) {
                    release()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing WakeLock", e)
        }
        wakeLock = null

        _isServiceRunning.value = false
        _isCurrentlySnoring.value = false
        _liveAnalysis.value = null
        _sessionStartTime.value = 0L
        _sessionEventCount.value = 0
        _isMediaPlaying.value = false
        _isDetectionSuspendedForMedia.value = false
        _configuredInputDeviceName.value = AudioInputDevice.DEFAULT_DEVICE.name
        _activeInputDeviceName.value = AudioInputDevice.DEFAULT_DEVICE.name
        _isFallbackActive.value = false
        super.onDestroy()
    }
}

