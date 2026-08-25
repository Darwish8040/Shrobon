package com.shrobon.audio

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.shrobon.MainActivity
import com.shrobon.R
import com.shrobon.diagnostics.DiagnosticLog
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

@SuppressLint("InlinedApi")
class HearingService : Service(), NativeAudioEngine.Listener {
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager
    private lateinit var audioExecutor: ScheduledExecutorService
    private lateinit var audioEngine: NativeAudioEngine
    private lateinit var wakeLock: PowerManager.WakeLock
    private val mainHandler = Handler(Looper.getMainLooper())

    private var audioFocusRequest: AudioFocusRequest? = null
    private var dspConfiguration = DspConfiguration.fromControls(
        hearingVolume = 75,
        noiseReductionEnabled = true,
        automaticSpeechEqEnabled = true,
        volumeBoosterEnabled = false,
        volumeBoosterLevel = AudioSafetyPolicy.InitialBoosterLevel,
        extendedGainEnabled = false,
        leftVolume = 100,
        rightVolume = 100,
        balance = 0,
    )
    private var requestedInputDeviceId = 0
    private var requestedOutputDeviceId = 0
    private var feedbackMessageUntilMillis = 0L
    private var feedbackNoticeVisible = false
    private val commandGate = ServiceCommandGate()
    private val interruptionPolicy = HearingInterruptionPolicy()
    private var powerSaveMode = false
    private var thermalStatus = PowerManager.THERMAL_STATUS_NONE
    private var nextMicrophoneRetryMillis = 0L
    private var nextAudioFocusRetryMillis = 0L
    private var audioFocusHeld = false
    private var audioFocusPending = false
    @Volatile
    private var foregroundStarted = false
    @Volatile
    private var destroyed = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> dispatchToAudio {
                audioFocusHeld = true
                audioFocusPending = false
                setInterruption(HearingInterruption.MEDIA, present = false)
            }
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> dispatchToAudio {
                audioFocusHeld = false
                audioFocusPending = change != AudioManager.AUDIOFOCUS_LOSS
                setInterruption(HearingInterruption.MEDIA, present = true)
                if (isCommunicationActive()) {
                    setInterruption(HearingInterruption.CALL, present = true)
                }
            }
        }
    }

    private val thermalStatusListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            dispatchToAudio {
                updateThermalStatus(status)
            }
        }
    } else {
        null
    }

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) return
            dispatchToAudio {
                updatePowerSaveMode(powerManager.isPowerSaveMode)
            }
        }
    }

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            if (destroyed || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
            val inputSessionId = audioEngine.inputSessionId()
            if (inputSessionId <= 0) return
            val captureSilenced = configs
                .firstOrNull { it.clientAudioSessionId == inputSessionId }
                ?.isClientSilenced == true
            if (captureSilenced) {
                dispatchToAudio {
                    setInterruption(HearingInterruption.MICROPHONE, present = true)
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (destroyed) return
            val removedIds = removedDevices.mapTo(hashSetOf(), AudioDeviceInfo::getId)
            dispatchToAudio {
                val session = HearingSession.snapshot.value
                val selectedDeviceWasRemoved = requestedInputDeviceId in removedIds ||
                    requestedOutputDeviceId in removedIds
                val activeDeviceWasRemoved = session.actualInputDeviceId in removedIds ||
                    session.actualOutputDeviceId in removedIds
                if (session.state.isStartingOrPassingAudio &&
                    (selectedDeviceWasRemoved || activeDeviceWasRemoved)
                ) {
                    handleDeviceDisconnected()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        DiagnosticLog.initialize(this)
        DiagnosticLog.info("hearing-service", "created")
        audioManager = getSystemService(AudioManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        powerSaveMode = powerManager.isPowerSaveMode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatus = powerManager.currentThermalStatus
            interruptionPolicy.setInterruption(
                HearingInterruption.THERMAL,
                thermalStatus >= PowerManager.THERMAL_STATUS_CRITICAL,
            )
        }
        audioExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "ShrobonAudioControl")
        }
        audioEngine = NativeAudioEngine(this, assets)
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)
        audioManager.registerAudioRecordingCallback(recordingCallback, mainHandler)
        ContextCompat.registerReceiver(
            this,
            powerSaveReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        audioExecutor.scheduleWithFixedDelay(
            {
                if (HearingSession.snapshot.value.state.isPassingAudio) {
                    if (audioEngine.consumeEnhancementFailureDetected()) {
                        DiagnosticLog.info(
                            "speech-enhancement",
                            "DeepFilterNet3 runtime failure; unenhanced audio was not used",
                        )
                        audioEngine.stop()
                        releaseWakeLock()
                        HearingSession.update(
                            HearingSessionState.ERROR,
                            HearingSessionError.AUDIO_ENGINE,
                        )
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        foregroundStarted = false
                        stopSelf()
                    } else {
                        if (audioEngine.consumeFeedbackDetected()) {
                            feedbackMessageUntilMillis = SystemClock.elapsedRealtime() +
                                FeedbackMessageMillis
                        }
                        val feedbackVisible = SystemClock.elapsedRealtime() <
                            feedbackMessageUntilMillis
                        HearingSession.updateTelemetry(
                            level = audioEngine.inputLevel(),
                            feedbackDetected = feedbackVisible,
                        )
                        if (feedbackNoticeVisible != feedbackVisible) {
                            feedbackNoticeVisible = feedbackVisible
                            updateNotification(active = true)
                        }
                    }
                }
            },
            0,
            MeterUpdateMillis,
            TimeUnit.MILLISECONDS,
        )
        audioExecutor.scheduleWithFixedDelay(
            ::pollInterruptions,
            0,
            InterruptionPollMillis,
            TimeUnit.MILLISECONDS,
        )
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:HearingLoop",
        ).apply { setReferenceCounted(false) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createNotificationChannel()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatusListener?.let { powerManager.addThermalStatusListener(mainExecutor, it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            HearingSession.update(HearingSessionState.OFF)
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        when (intent.action ?: ActionStart) {
            ActionStart, ActionResume -> {
                val command = commandGate.next()
                DiagnosticLog.info("hearing-service", "start requested")
                updateDspConfiguration(intent)
                updateRequestedDevices(intent)
                if (!promoteToForeground(active = true)) return START_NOT_STICKY
                HearingSession.update(HearingSessionState.STARTING)
                audioExecutor.execute {
                    if (!commandGate.isCurrent(command)) return@execute
                    interruptionPolicy.requestStart()
                    reconcileInterruptionState(requestFocus = true)
                }
            }
            ActionPause -> {
                val command = commandGate.next()
                DiagnosticLog.info("hearing-service", "pause requested")
                audioExecutor.execute {
                    if (!commandGate.isCurrent(command)) return@execute
                    interruptionPolicy.requestPause()
                    pauseAudio(HearingSessionState.PAUSED_USER)
                    abandonAudioFocus()
                }
            }
            ActionSetDsp -> {
                updateDspConfiguration(intent)
                audioExecutor.execute {
                    applyDspConfiguration()
                }
            }
            ActionSetRoute -> audioExecutor.execute {
                val previousInputDeviceId = requestedInputDeviceId
                val previousOutputDeviceId = requestedOutputDeviceId
                updateRequestedDevices(intent)
                val state = HearingSession.snapshot.value.state
                if (AudioRouteRestartPolicy.shouldRestart(
                        state = state,
                        previousInputDeviceId = previousInputDeviceId,
                        previousOutputDeviceId = previousOutputDeviceId,
                        requestedInputDeviceId = requestedInputDeviceId,
                        requestedOutputDeviceId = requestedOutputDeviceId,
                    )
                ) {
                    DiagnosticLog.info(
                        "audio-route",
                        "restart input=$requestedInputDeviceId output=$requestedOutputDeviceId",
                    )
                    audioEngine.stop()
                    releaseWakeLock()
                    HearingSession.update(HearingSessionState.STARTING)
                    startAudio(requestFocus = !audioFocusHeld && !audioFocusPending)
                }
            }
            ActionStop -> {
                val command = commandGate.next()
                DiagnosticLog.info("hearing-service", "stop requested")
                audioExecutor.execute {
                    interruptionPolicy.requestPause()
                    stopAudio()
                    mainHandler.post stopFinalizer@{
                        if (destroyed || !commandGate.isCurrent(command)) return@stopFinalizer
                        HearingSession.update(HearingSessionState.OFF)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        foregroundStarted = false
                        stopSelfResult(startId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onNativeAudioError(error: NativeAudioEngine.NativeError) {
        if (destroyed) return
        DiagnosticLog.info("native-audio", "error=${error.name}")
        dispatchToAudio {
            audioEngine.stop()
            releaseWakeLock()
            when (error) {
                NativeAudioEngine.NativeError.Disconnected -> {
                    handleDeviceDisconnected()
                }
                NativeAudioEngine.NativeError.Fatal -> {
                    HearingSession.update(
                        HearingSessionState.ERROR,
                        HearingSessionError.AUDIO_ENGINE,
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    foregroundStarted = false
                    stopSelf()
                }
            }
        }
    }

    override fun onDestroy() {
        destroyed = true
        DiagnosticLog.info("hearing-service", "destroyed")
        commandGate.next()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatusListener?.let { powerManager.removeThermalStatusListener(it) }
        }
        runCatching { unregisterReceiver(powerSaveReceiver) }
        audioManager.unregisterAudioRecordingCallback(recordingCallback)
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        audioExecutor.shutdownNow()
        stopAudio()
        audioEngine.close()
        if (HearingSession.snapshot.value.state != HearingSessionState.ERROR) {
            HearingSession.update(HearingSessionState.OFF)
        }
        super.onDestroy()
    }

    private fun dispatchToAudio(block: () -> Unit) {
        if (destroyed || !::audioExecutor.isInitialized) return
        try {
            audioExecutor.execute(block)
        } catch (_: RejectedExecutionException) {
            Unit
        }
    }

    private fun pollInterruptions() {
        if (destroyed) return
        setInterruption(HearingInterruption.CALL, isCommunicationActive())

        val now = SystemClock.elapsedRealtime()
        if (interruptionPolicy.shouldRetryMicrophone && now >= nextMicrophoneRetryMillis) {
            nextMicrophoneRetryMillis = now + MicrophoneRetryMillis
            interruptionPolicy.setInterruption(HearingInterruption.MICROPHONE, present = false)
            DiagnosticLog.info("microphone", "retrying capture")
            reconcileInterruptionState(requestFocus = false)
        }
        if (
            interruptionPolicy.pauseState == HearingSessionState.PAUSED_MEDIA &&
            interruptionPolicy.userWantsHearing &&
            !audioFocusPending &&
            !audioManager.isMusicActive &&
            now >= nextAudioFocusRetryMillis
        ) {
            nextAudioFocusRetryMillis = now + AudioFocusRetryMillis
            interruptionPolicy.setInterruption(HearingInterruption.MEDIA, present = false)
            reconcileInterruptionState(requestFocus = true)
        }
    }

    private fun setInterruption(interruption: HearingInterruption, present: Boolean) {
        if (!interruptionPolicy.setInterruption(interruption, present)) return
        DiagnosticLog.info(
            "interruption",
            "${interruption.name.lowercase()}=${if (present) "paused" else "cleared"}",
        )
        if (interruption == HearingInterruption.MICROPHONE && present) {
            nextMicrophoneRetryMillis = SystemClock.elapsedRealtime() + MicrophoneRetryMillis
        }
        reconcileInterruptionState(requestFocus = false)
    }

    private fun reconcileInterruptionState(requestFocus: Boolean) {
        if (destroyed || !interruptionPolicy.userWantsHearing) return
        val pauseState = interruptionPolicy.pauseState
        if (pauseState != null) {
            val currentState = HearingSession.snapshot.value.state
            if (currentState.isStartingOrPassingAudio) {
                pauseAudio(pauseState)
            } else if (currentState != pauseState) {
                HearingSession.update(pauseState)
                updateNotification(active = false)
            }
            return
        }
        if (HearingSession.snapshot.value.state.isStartingOrPassingAudio) return

        HearingSession.update(HearingSessionState.STARTING)
        updateNotification(active = false)
        startAudio(requestFocus = requestFocus || (!audioFocusHeld && !audioFocusPending))
    }

    private fun updatePowerSaveMode(enabled: Boolean) {
        if (powerSaveMode == enabled) return
        powerSaveMode = enabled
        DiagnosticLog.info("power", "battery-saver=$enabled")
        if (HearingSession.snapshot.value.state.isPassingAudio) applyDspConfiguration()
    }

    private fun updateThermalStatus(status: Int) {
        if (thermalStatus == status) return
        thermalStatus = status
        DiagnosticLog.info("thermal", "status=$status")
        setInterruption(
            HearingInterruption.THERMAL,
            status >= PowerManager.THERMAL_STATUS_CRITICAL,
        )
        if (HearingSession.snapshot.value.state.isPassingAudio) applyDspConfiguration()
    }

    private fun isCommunicationActive(): Boolean =
        audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION

    private fun startAudio(requestFocus: Boolean) {
        if (destroyed) return
        if (!interruptionPolicy.shouldRunAudio) {
            interruptionPolicy.pauseState?.let {
                HearingSession.update(it)
                updateNotification(active = false)
            }
            return
        }
        if (!requestedHeadphoneIsAvailable()) {
            handleHeadphonesRequired()
            return
        }
        if (!requestedDevicesAreAvailable()) {
            handleDeviceDisconnected()
            return
        }
        if (requestFocus) {
            when (requestAudioFocus()) {
                AudioFocusResult.GRANTED -> Unit
                AudioFocusResult.DELAYED,
                AudioFocusResult.FAILED,
                -> {
                    setInterruption(HearingInterruption.MEDIA, present = true)
                    return
                }
            }
        }

        val defaultSampleRate = audioManager
            .getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull()
            ?: 0
        val defaultFramesPerBurst = audioManager
            .getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
            ?.toIntOrNull()
            ?: 0
        feedbackMessageUntilMillis = 0L
        feedbackNoticeVisible = false
        when (
            audioEngine.start(
                configuration = dspConfiguration.copy(
                    hearingGain = 0f,
                    volumeBoosterEnabled = false,
                    boosterGain = 1f,
                ),
                defaultSampleRate = defaultSampleRate,
                defaultFramesPerBurst = defaultFramesPerBurst,
                inputDeviceId = requestedInputDeviceId,
                outputDeviceId = requestedOutputDeviceId,
            )
        ) {
            NativeAudioEngine.StartResult.Active -> {
                if (!actualOutputIsHeadphone()) {
                    handleHeadphonesRequired()
                    return
                }
                applyDspConfiguration()
                acquireWakeLock()
                HearingSession.update(
                    HearingSessionState.ACTIVE,
                    sampleRate = audioEngine.sampleRate(),
                    actualInputDeviceId = audioEngine.inputDeviceId().takeIf { it > 0 },
                    actualOutputDeviceId = audioEngine.outputDeviceId().takeIf { it > 0 },
                )
                updateNotification(active = true)
                DiagnosticLog.info(
                    "native-audio",
                    "active sampleRate=${audioEngine.sampleRate()} " +
                        "enhancement=DeepFilterNet3 required=true",
                )
            }
            NativeAudioEngine.StartResult.RouteFallback -> {
                if (!actualOutputIsHeadphone()) {
                    handleHeadphonesRequired()
                    return
                }
                applyDspConfiguration()
                acquireWakeLock()
                HearingSession.update(
                    HearingSessionState.ACTIVE,
                    sampleRate = audioEngine.sampleRate(),
                    actualInputDeviceId = audioEngine.inputDeviceId().takeIf { it > 0 },
                    actualOutputDeviceId = audioEngine.outputDeviceId().takeIf { it > 0 },
                    routeFallback = true,
                )
                updateNotification(active = true)
                DiagnosticLog.info(
                    "native-audio",
                    "active route=fallback enhancement=DeepFilterNet3 required=true",
                )
            }
            NativeAudioEngine.StartResult.InputUnavailable -> {
                DiagnosticLog.info("native-audio", "microphone unavailable")
                releaseWakeLock()
                setInterruption(HearingInterruption.MICROPHONE, present = true)
            }
            NativeAudioEngine.StartResult.EnhancementUnavailable -> {
                DiagnosticLog.info(
                    "speech-enhancement",
                    "DeepFilterNet3 initialization failed; unenhanced audio was not started",
                )
                releaseWakeLock()
                HearingSession.update(
                    HearingSessionState.ERROR,
                    HearingSessionError.AUDIO_ENGINE,
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                foregroundStarted = false
                stopSelf()
            }
            NativeAudioEngine.StartResult.Error -> {
                DiagnosticLog.info("native-audio", "start failed")
                releaseWakeLock()
                HearingSession.update(
                    HearingSessionState.ERROR,
                    HearingSessionError.AUDIO_ENGINE,
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                foregroundStarted = false
                stopSelf()
            }
        }
    }

    private fun pauseAudio(pausedState: HearingSessionState) {
        if (!HearingSession.snapshot.value.state.isStartingOrPassingAudio) return
        audioEngine.stop()
        releaseWakeLock()
        HearingSession.update(pausedState)
        updateNotification(active = false)
    }

    private fun stopAudio() {
        audioEngine.stop()
        releaseWakeLock()
        abandonAudioFocus()
    }

    private fun handleDeviceDisconnected() {
        audioEngine.stop()
        releaseWakeLock()
        abandonAudioFocus()
        HearingSession.update(HearingSessionState.DEVICE_DISCONNECTED)
        updateNotification(active = false)
    }

    private fun handleHeadphonesRequired() {
        audioEngine.stop()
        releaseWakeLock()
        abandonAudioFocus()
        HearingSession.reportHeadphonesDisconnected()
        updateNotification(active = false)
    }

    private fun updateRequestedDevices(intent: Intent?) {
        if (intent?.hasExtra(ExtraInputDeviceId) == true) {
            requestedInputDeviceId = intent.getIntExtra(ExtraInputDeviceId, 0).coerceAtLeast(0)
        }
        if (intent?.hasExtra(ExtraOutputDeviceId) == true) {
            requestedOutputDeviceId = intent.getIntExtra(ExtraOutputDeviceId, 0).coerceAtLeast(0)
        }
    }

    private fun updateDspConfiguration(intent: Intent?) {
        if (intent?.hasExtra(ExtraHearingGain) != true) return
        dspConfiguration = DspConfiguration(
            hearingGain = intent.getFloatExtra(
                ExtraHearingGain,
                dspConfiguration.hearingGain,
            ),
            noiseReductionEnabled = intent.getBooleanExtra(
                ExtraNoiseReduction,
                dspConfiguration.noiseReductionEnabled,
            ),
            automaticSpeechEqEnabled = intent.getBooleanExtra(
                ExtraAutomaticSpeechEq,
                dspConfiguration.automaticSpeechEqEnabled,
            ),
            volumeBoosterEnabled = intent.getBooleanExtra(
                ExtraVolumeBooster,
                dspConfiguration.volumeBoosterEnabled,
            ),
            boosterGain = intent.getFloatExtra(
                ExtraBoosterGain,
                dspConfiguration.boosterGain,
            ),
            leftGain = intent.getFloatExtra(ExtraLeftGain, dspConfiguration.leftGain),
            rightGain = intent.getFloatExtra(ExtraRightGain, dspConfiguration.rightGain),
            balance = intent.getFloatExtra(ExtraBalance, dspConfiguration.balance),
            noiseSuppressionLevel = intent.getFloatExtra(
                ExtraNoiseSuppressionLevel,
                dspConfiguration.noiseSuppressionLevel,
            ),
            distantVoiceBoost = intent.getFloatExtra(
                ExtraDistantVoiceBoost,
                dspConfiguration.distantVoiceBoost,
            ),
            noiseGateThreshold = intent.getFloatExtra(
                ExtraNoiseGateThreshold,
                dspConfiguration.noiseGateThreshold,
            ),
            speechClarityBoost = intent.getFloatExtra(
                ExtraSpeechClarityBoost,
                dspConfiguration.speechClarityBoost,
            ),
            manualEqBassDb = intent.getFloatExtra(
                ExtraManualEqBass,
                dspConfiguration.manualEqBassDb,
            ),
            manualEqVoiceClarityDb = intent.getFloatExtra(
                ExtraManualEqVoiceClarity,
                dspConfiguration.manualEqVoiceClarityDb,
            ),
            manualEqTrebleDb = intent.getFloatExtra(
                ExtraManualEqTreble,
                dspConfiguration.manualEqTrebleDb,
            ),
        ).sanitized()
    }

    private fun requestedDevicesAreAvailable(): Boolean {
        val inputAvailable = requestedInputDeviceId == 0 || audioManager
            .getDevices(AudioManager.GET_DEVICES_INPUTS)
            .any { it.id == requestedInputDeviceId }
        return inputAvailable && requestedHeadphoneIsAvailable()
    }

    private fun requestedHeadphoneIsAvailable(): Boolean {
        val requestedOutput = audioManager
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == requestedOutputDeviceId }
        return requestedOutputDeviceId > 0 && AudioOutputSafety.isHeadphoneOutput(requestedOutput)
    }

    private fun applyDspConfiguration() {
        val config = effectiveDspConfiguration()
        DiagnosticLog.verbose(
            "dsp",
            "gain=${String.format(java.util.Locale.US, "%.2f", config.hearingGain)} " +
                "noiseReduction=${config.noiseReductionEnabled} " +
                "automaticEq=${config.automaticSpeechEqEnabled} " +
                "suppression=${(config.noiseSuppressionLevel * 100).toInt()}% " +
                "distantBoost=${String.format(java.util.Locale.US, "%.1fx", config.distantVoiceBoost)} " +
                "gate=${String.format(java.util.Locale.US, "%.3f", config.noiseGateThreshold)} " +
                "clarityBoost=${String.format(java.util.Locale.US, "%.1fx", config.speechClarityBoost)} " +
                "booster=${config.volumeBoosterEnabled}(${String.format(java.util.Locale.US, "%.1fx", config.boosterGain)}) " +
                "L=${(config.leftGain * 100).toInt()}% R=${(config.rightGain * 100).toInt()}% bal=${config.balance}",
        )
        audioEngine.setDspConfiguration(config)
    }

    private fun effectiveDspConfiguration(): DspConfiguration {
        val actualOutputDeviceId = audioEngine.outputDeviceId()
        val actualOutput = audioManager
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == actualOutputDeviceId }
        val outputSafeConfiguration = if (!AudioOutputSafety.isHeadphoneOutput(actualOutput)) {
            dspConfiguration.copy(
                hearingGain = 0f,
                volumeBoosterEnabled = false,
                boosterGain = 1f,
            )
        } else {
            dspConfiguration
        }
        val reduceOptionalProcessing = powerSaveMode ||
            thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        return if (reduceOptionalProcessing) {
            outputSafeConfiguration.copy(noiseReductionEnabled = false)
        } else {
            outputSafeConfiguration
        }
    }

    private fun actualOutputIsHeadphone(): Boolean {
        val actualOutputDeviceId = audioEngine.outputDeviceId()
        val actualOutput = audioManager
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == actualOutputDeviceId }
        return AudioOutputSafety.isHeadphoneOutput(actualOutput)
    }

    private fun requestAudioFocus(): AudioFocusResult {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
        return when (result) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> {
                audioFocusHeld = true
                audioFocusPending = false
                AudioFocusResult.GRANTED
            }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> {
                audioFocusHeld = false
                audioFocusPending = true
                AudioFocusResult.DELAYED
            }
            else -> {
                audioFocusHeld = false
                audioFocusPending = false
                AudioFocusResult.FAILED
            }
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
        audioFocusHeld = false
        audioFocusPending = false
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (!wakeLock.isHeld) wakeLock.acquire()
    }

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun promoteToForeground(active: Boolean): Boolean {
        return try {
            val notification = createNotification(active)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NotificationId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NotificationId, notification)
            }
            foregroundStarted = true
            true
        } catch (_: SecurityException) {
            HearingSession.update(
                HearingSessionState.ERROR,
                HearingSessionError.MICROPHONE_PERMISSION,
            )
            stopSelf()
            false
        }
    }

    private fun updateNotification(active: Boolean) {
        if (foregroundStarted) notificationManager.notify(NotificationId, createNotification(active))
    }

    private fun createNotification(active: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            RequestOpenApp,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val actionIntent = PendingIntent.getService(
            this,
            RequestNotificationAction,
            intent(this, if (active) ActionPause else ActionResume),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnected = HearingSession.snapshot.value.state ==
            HearingSessionState.DEVICE_DISCONNECTED
        val builder = NotificationCompat.Builder(this, NotificationChannelId)
            .setSmallIcon(R.drawable.ic_hearing_notification)
            .setContentTitle(
                getString(
                    if (disconnected) R.string.hearing_device_disconnected
                    else if (active) R.string.hearing_notification_on
                    else R.string.hearing_notification_paused,
                ),
            )
            .setContentText(
                getString(
                    if (HearingSession.snapshot.value.feedbackDetected) {
                        R.string.feedback_detected
                    } else {
                        R.string.local_processing_footer
                    },
                ),
            )
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (!disconnected) {
            builder.addAction(
                0,
                getString(if (active) R.string.pause else R.string.resume),
                actionIntent,
            )
        }
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NotificationChannelId,
            getString(R.string.hearing_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.hearing_notification_channel_description)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private enum class AudioFocusResult {
        GRANTED,
        DELAYED,
        FAILED,
    }

    companion object {
        const val ActionStart = "com.shrobon.action.START_HEARING"
        const val ActionPause = "com.shrobon.action.PAUSE_HEARING"
        const val ActionResume = "com.shrobon.action.RESUME_HEARING"
        const val ActionStop = "com.shrobon.action.STOP_HEARING"
        const val ActionSetDsp = "com.shrobon.action.SET_DSP_CONFIGURATION"
        const val ActionSetRoute = "com.shrobon.action.SET_AUDIO_ROUTE"
        const val ExtraHearingGain = "hearing_gain"
        const val ExtraNoiseReduction = "noise_reduction"
        const val ExtraAutomaticSpeechEq = "automatic_speech_eq"
        const val ExtraVolumeBooster = "volume_booster"
        const val ExtraBoosterGain = "booster_gain"
        const val ExtraLeftGain = "left_gain"
        const val ExtraRightGain = "right_gain"
        const val ExtraBalance = "balance"
        const val ExtraNoiseSuppressionLevel = "noise_suppression_level"
        const val ExtraDistantVoiceBoost = "distant_voice_boost"
        const val ExtraNoiseGateThreshold = "noise_gate_threshold"
        const val ExtraSpeechClarityBoost = "speech_clarity_boost"
        const val ExtraManualEqBass = "manual_eq_bass"
        const val ExtraManualEqVoiceClarity = "manual_eq_voice_clarity"
        const val ExtraManualEqTreble = "manual_eq_treble"
        const val ExtraInputDeviceId = "input_device_id"
        const val ExtraOutputDeviceId = "output_device_id"

        private const val NotificationChannelId = "hearing_assistance"
        private const val NotificationId = 40
        private const val RequestOpenApp = 41
        private const val RequestNotificationAction = 42
        private const val MeterUpdateMillis = 32L
        private const val FeedbackMessageMillis = 5000L
        private const val InterruptionPollMillis = 500L
        private const val MicrophoneRetryMillis = 1000L
        private const val AudioFocusRetryMillis = 1000L

        fun intent(context: Context, action: String): Intent =
            Intent(context, HearingService::class.java).setAction(action)
    }
}
