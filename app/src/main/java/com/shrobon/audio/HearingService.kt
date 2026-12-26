package com.shrobon.audio

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.annotation.RequiresApi
import com.shrobon.MainActivity
import com.shrobon.R
import com.shrobon.data.SpeechEnhancementModel
import com.shrobon.diagnostics.DiagnosticLog
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class HearingService : Service(), NativeAudioEngine.Listener {
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager
    private lateinit var audioExecutor: ScheduledExecutorService
    private lateinit var audioEngine: NativeAudioEngine
    private lateinit var bluetoothRoute: BluetoothInputRoute
    private lateinit var wakeLock: PowerManager.WakeLock
    private val mainHandler = Handler(Looper.getMainLooper())

    private var audioFocusRequest: AudioFocusRequest? = null
    private var dspConfiguration = DspConfiguration.fromControls(
        hearingVolume = 75,
        speechEqualizerEnabled = true,
        volumeBoosterEnabled = false,
        volumeBoosterLevel = AudioSafetyPolicy.InitialBoosterLevel,
        extendedGainEnabled = false,
        leftVolume = 100,
        rightVolume = 100,
        balance = 0,
        speechEnhancementModel = com.shrobon.data.SpeechEnhancementModel.defaultForSupport(NativeAudioEngine.isNiraSupported()),
    )
    private var requestedInputDeviceId = 0
    private var requestedOutputDeviceId = 0
    private var feedbackMessageUntilMillis = 0L
    private var feedbackNoticeVisible = false
    private val commandGate = ServiceCommandGate()
    private val inputRecoveryPolicy = AudioInputRecoveryPolicy()
    @Volatile
    private var foregroundStarted = false
    @Volatile
    private var destroyed = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> audioExecutor.execute {
                val state = HearingSession.snapshot.value.state
                if (state == HearingSessionState.PAUSED_MEDIA ||
                    state == HearingSessionState.PAUSED_CALL
                ) {
                    startAudio(requestFocus = false)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> audioExecutor.execute {
                val pausedState = if (
                    audioManager.mode == AudioManager.MODE_IN_CALL ||
                    audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
                ) {
                    HearingSessionState.PAUSED_CALL
                } else {
                    HearingSessionState.PAUSED_MEDIA
                }
                pauseAudio(pausedState)
            }
        }
    }

    private val thermalStatusListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            if (status >= PowerManager.THERMAL_STATUS_SEVERE) {
                audioExecutor.execute { pauseAudio(HearingSessionState.PAUSED_THERMAL) }
            } else if (HearingSession.snapshot.value.state == HearingSessionState.PAUSED_THERMAL) {
                audioExecutor.execute { startAudio(requestFocus = true) }
            }
        }
    } else {
        null
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (destroyed) return
            val removedIds = removedDevices.mapTo(hashSetOf(), AudioDeviceInfo::getId)
            audioExecutor.execute {
                val session = HearingSession.snapshot.value
                val selectedDeviceWasRemoved = requestedInputDeviceId in removedIds ||
                    requestedOutputDeviceId in removedIds
                val activeDeviceWasRemoved = session.actualInputDeviceId in removedIds ||
                    session.actualOutputDeviceId in removedIds
                if (session.state.isStartingOrPassingAudio && !bluetoothRoute.isPreparing &&
                    ((!bluetoothRoute.ownsRoute && selectedDeviceWasRemoved) || activeDeviceWasRemoved)
                ) {
                    handleDeviceDisconnected()
                }
            }
        }
    }

    private var lastAudioDiagnosticsMillis = 0L

    override fun onCreate() {
        super.onCreate()
        DiagnosticLog.initialize(this)
        DiagnosticLog.info("hearing-service", "created")
        audioManager = getSystemService(AudioManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        audioExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "ShrobonAudioControl")
        }
        audioEngine = NativeAudioEngine(this, assets)
        bluetoothRoute = BluetoothInputRoute(this, audioManager, audioExecutor)
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)
        audioExecutor.scheduleWithFixedDelay(
            {
                if (HearingSession.snapshot.value.state.isPassingAudio) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastAudioDiagnosticsMillis >= 10_000L) {
                        lastAudioDiagnosticsMillis = now
                        DiagnosticLog.info("audio-counters",
                            "missingInput,inputXruns,outputXruns,modelFailures,feedbackMutes," +
                            "inferenceOverruns,callbackOverruns,lastInferenceUs,lastCallbackUs," +
                            "niraProcessedFrames,niraExpiredFrames,inputFramesRead=" +
                            audioEngine.diagnostics().joinToString(","))
                    }
                    if (!bluetoothRoute.isReady()) {
                        handleDeviceDisconnected()
                    } else if (audioEngine.consumeEnhancementFailureDetected()) {
                        DiagnosticLog.info(
                            "speech-enhancement",
                            "Enhancement runtime failure; unenhanced audio was not used",
                        )
                        stopAudioStream()
                        releaseWakeLock()
                        HearingSession.update(
                            HearingSessionState.ERROR,
                            HearingSessionError.AUDIO_ENGINE,
                        )
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        foregroundStarted = false
                        stopSelf()
                    } else if (recoverStalledInput(now)) {
                        Unit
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
        when (intent?.action ?: ActionStart) {
            ActionStart, ActionResume -> {
                val command = commandGate.next()
                DiagnosticLog.info("hearing-service", "start requested")
                updateDspConfiguration(intent)
                updateRequestedDevices(intent)
                if (!promoteToForeground(active = true)) return START_NOT_STICKY
                HearingSession.update(HearingSessionState.STARTING)
                audioExecutor.execute {
                    if (commandGate.isCurrent(command)) {
                        inputRecoveryPolicy.reset()
                        startAudio(requestFocus = true)
                    }
                }
            }
            ActionPause -> {
                val command = commandGate.next()
                DiagnosticLog.info("hearing-service", "pause requested")
                audioExecutor.execute {
                    if (!commandGate.isCurrent(command)) return@execute
                    pauseAudio(HearingSessionState.PAUSED_USER)
                    abandonAudioFocus()
                }
            }
            ActionSetDsp -> {
                audioExecutor.execute {
                    val previousModel = dspConfiguration.speechEnhancementModel
                    updateDspConfiguration(intent)
                    val state = HearingSession.snapshot.value.state
                    if (previousModel != dspConfiguration.speechEnhancementModel &&
                        state.isStartingOrPassingAudio
                    ) {
                        inputRecoveryPolicy.reset()
                        stopAudioStream()
                        releaseWakeLock()
                        HearingSession.update(HearingSessionState.STARTING)
                        startAudio(requestFocus = false)
                    } else {
                        applyDspConfiguration()
                    }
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
                    inputRecoveryPolicy.reset()
                    stopAudioStream()
                    releaseWakeLock()
                    HearingSession.update(HearingSessionState.STARTING)
                    startAudio(requestFocus = !state.isStartingOrPassingAudio)
                }
            }
            ActionStop -> {
                val command = commandGate.next()
                DiagnosticLog.info("hearing-service", "stop requested")
                audioExecutor.execute {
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

    override fun onNativeAudioError(error: NativeAudioEngine.NativeError, generation: Long) {
        if (destroyed) return
        DiagnosticLog.info("native-audio", "error=${error.name}")
        audioExecutor.execute {
            if (!audioEngine.isCurrentStream(generation)) {
                DiagnosticLog.info("native-audio", "ignored stale stream error generation=$generation")
                return@execute
            }
            stopAudioStream()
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
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        audioExecutor.execute {
            stopAudio()
            audioEngine.close()
        }
        audioExecutor.shutdown()
        if (HearingSession.snapshot.value.state != HearingSessionState.ERROR) {
            HearingSession.update(HearingSessionState.OFF)
        }
        super.onDestroy()
    }

    private fun startAudio(requestFocus: Boolean, recoveringInput: Boolean = false) {
        if (destroyed) return
        stopAudioStream()
        releaseWakeLock()
        if (requestFocus && !requestAudioFocus()) {
            HearingSession.update(HearingSessionState.PAUSED_MEDIA)
            updateNotification(active = false)
            return
        }

        HearingSession.update(HearingSessionState.STARTING)
        acquireWakeLock()
        bluetoothRoute.prepare(requestedInputDeviceId, requestedOutputDeviceId) { route ->
            if (destroyed) return@prepare
            if (route == null) {
                if (audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).none(AudioOutputSafety::isHeadphoneOutput)) {
                    handleHeadphonesRequired()
                    return@prepare
                }
                releaseWakeLock()
                abandonAudioFocus()
                HearingSession.update(HearingSessionState.PAUSED_MIC_CONFLICT)
                updateNotification(active = false)
            } else {
                if (!route.communication) {
                    requestedInputDeviceId = route.inputId
                    requestedOutputDeviceId = route.outputId
                }
                val output = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .firstOrNull { it.id == route.outputId }
                if (!AudioOutputSafety.isHeadphoneOutput(output)) {
                    handleHeadphonesRequired()
                    return@prepare
                }
                startPreparedAudio(route, forceCompatibilityMode = recoveringInput)
            }
        }
    }

    private fun startPreparedAudio(route: BluetoothInputRoute.Route, forceCompatibilityMode: Boolean) {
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
                    outputMutedForSafety = true,
                    hearingGain = 0f,
                    volumeBoosterEnabled = false,
                    boosterGain = 1f,
                ),
                defaultSampleRate = defaultSampleRate,
                defaultFramesPerBurst = defaultFramesPerBurst,
                inputDeviceId = route.inputId,
                outputDeviceId = route.outputId,
                communicationRoute = route.communication,
                forceCompatibilityMode = forceCompatibilityMode,
            )
        ) {
            NativeAudioEngine.StartResult.Active -> {
                inputRecoveryPolicy.streamStarted()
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
                        "model=${dspConfiguration.speechEnhancementModel} " +
                        "clarity=${dspConfiguration.speechEqualizerEnabled}",
                )
            }
            NativeAudioEngine.StartResult.RouteFallback -> {
                inputRecoveryPolicy.streamStarted()
                if (route.communication && (audioEngine.inputDeviceId() != route.inputId ||
                        audioEngine.outputDeviceId() != route.outputId)) {
                    DiagnosticLog.info("bluetooth-route", "native mismatch input=${audioEngine.inputDeviceId()}/${route.inputId} " +
                        "output=${audioEngine.outputDeviceId()}/${route.outputId}")
                    pauseAudio(HearingSessionState.PAUSED_MIC_CONFLICT)
                    abandonAudioFocus()
                    return
                }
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
                    "active route=fallback clarity=${dspConfiguration.speechEqualizerEnabled}",
                )
            }
            NativeAudioEngine.StartResult.InputUnavailable -> {
                bluetoothRoute.release()
                abandonAudioFocus()
                DiagnosticLog.info("native-audio", "microphone unavailable")
                releaseWakeLock()
                HearingSession.update(HearingSessionState.PAUSED_MIC_CONFLICT)
                updateNotification(active = false)
            }
            NativeAudioEngine.StartResult.EnhancementUnavailable -> {
                bluetoothRoute.release()
                DiagnosticLog.info(
                    "speech-enhancement",
                    "Enhancement initialization failed; unenhanced audio was not started",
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
                bluetoothRoute.release()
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
        stopAudioStream()
        releaseWakeLock()
        HearingSession.update(pausedState)
        updateNotification(active = false)
    }

    private fun recoverStalledInput(nowMillis: Long): Boolean {
        return when (inputRecoveryPolicy.check(audioEngine.inputFramesRead(), nowMillis)) {
            AudioInputRecoveryPolicy.Decision.Healthy -> false
            AudioInputRecoveryPolicy.Decision.Restart -> {
                DiagnosticLog.info("audio-input", "capture stalled; reopening input=$requestedInputDeviceId in compatibility mode")
                startAudio(requestFocus = false, recoveringInput = true)
                true
            }
            AudioInputRecoveryPolicy.Decision.Pause -> {
                DiagnosticLog.info("audio-input", "capture recovery exhausted; paused for retry")
                pauseAudio(HearingSessionState.PAUSED_MIC_CONFLICT)
                abandonAudioFocus()
                true
            }
        }
    }

    private fun stopAudioStream() {
        audioEngine.stop()
        bluetoothRoute.release()
    }

    private fun stopAudio() {
        stopAudioStream()
        releaseWakeLock()
        abandonAudioFocus()
    }

    private fun handleDeviceDisconnected() {
        stopAudioStream()
        releaseWakeLock()
        abandonAudioFocus()
        HearingSession.update(HearingSessionState.DEVICE_DISCONNECTED)
        updateNotification(active = false)
    }

    private fun handleHeadphonesRequired() {
        stopAudioStream()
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
            speechEqualizerEnabled = intent.getBooleanExtra(
                ExtraSpeechEqualizer,
                dspConfiguration.speechEqualizerEnabled,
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
            speechClarityBoost = intent.getFloatExtra(
                ExtraSpeechClarityBoost,
                dspConfiguration.speechClarityBoost,
            ),
            presenceGainDb = intent.getFloatExtra(ExtraPresenceGainDb, dspConfiguration.presenceGainDb),
            presenceFrequencyHz = intent.getFloatExtra(ExtraPresenceFrequencyHz, dspConfiguration.presenceFrequencyHz),
            lowMidCutDb = intent.getFloatExtra(ExtraLowMidCutDb, dspConfiguration.lowMidCutDb),
            lowMidFrequencyHz = intent.getFloatExtra(ExtraLowMidFrequencyHz, dspConfiguration.lowMidFrequencyHz),
            outputGainDb = intent.getFloatExtra(ExtraOutputGainDb, dspConfiguration.outputGainDb),
            speechEnhancementModel = SpeechEnhancementModel.fromNativeId(
                intent.getIntExtra(ExtraSpeechEnhancementModel, dspConfiguration.speechEnhancementModel.nativeId),
            ),
        ).sanitized()
    }

    private fun applyDspConfiguration() {
        val config = effectiveDspConfiguration()
        DiagnosticLog.verbose(
            "dsp",
            "gain=${String.format(java.util.Locale.US, "%.2f", config.hearingGain)} " +
                "model=${config.speechEnhancementModel} " +
                "clarity=${config.speechEqualizerEnabled} " +
                "suppression=${(config.noiseSuppressionLevel * 100).toInt()}% " +
                "distantBoost=${String.format(java.util.Locale.US, "%.1fx", config.distantVoiceBoost)} " +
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
        return if (!AudioOutputSafety.isHeadphoneOutput(actualOutput)) {
            dspConfiguration.copy(
                outputMutedForSafety = true,
                hearingGain = 0f,
                volumeBoosterEnabled = false,
                boosterGain = 1f,
            )
        } else {
            dspConfiguration
        }
    }

    private fun actualOutputIsHeadphone(): Boolean {
        val actualOutputDeviceId = audioEngine.outputDeviceId()
        val actualOutput = audioManager
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == actualOutputDeviceId }
        return AudioOutputSafety.isHeadphoneOutput(actualOutput)
    }

    private fun requestAudioFocus(): Boolean {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAcceptsDelayedFocusGain(false)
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
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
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

    companion object {
        const val ActionStart = "com.shrobon.action.START_HEARING"
        const val ActionPause = "com.shrobon.action.PAUSE_HEARING"
        const val ActionResume = "com.shrobon.action.RESUME_HEARING"
        const val ActionStop = "com.shrobon.action.STOP_HEARING"
        const val ActionSetDsp = "com.shrobon.action.SET_DSP_CONFIGURATION"
        const val ActionSetRoute = "com.shrobon.action.SET_AUDIO_ROUTE"
        const val ExtraHearingGain = "hearing_gain"
        const val ExtraSpeechEqualizer = "speech_equalizer"
        const val ExtraVolumeBooster = "volume_booster"
        const val ExtraBoosterGain = "booster_gain"
        const val ExtraLeftGain = "left_gain"
        const val ExtraRightGain = "right_gain"
        const val ExtraBalance = "balance"
        const val ExtraNoiseSuppressionLevel = "noise_suppression_level"
        const val ExtraDistantVoiceBoost = "distant_voice_boost"
        const val ExtraSpeechClarityBoost = "speech_clarity_boost"
        const val ExtraPresenceGainDb = "presenceGainDb"
        const val ExtraPresenceFrequencyHz = "presenceFrequencyHz"
        const val ExtraLowMidCutDb = "lowMidCutDb"
        const val ExtraLowMidFrequencyHz = "lowMidFrequencyHz"
        const val ExtraOutputGainDb = "outputGainDb"
        const val ExtraSpeechEnhancementModel = "speechEnhancementModel"
        const val ExtraInputDeviceId = "input_device_id"
        const val ExtraOutputDeviceId = "output_device_id"

        private const val NotificationChannelId = "hearing_assistance"
        private const val NotificationId = 40
        private const val RequestOpenApp = 41
        private const val RequestNotificationAction = 42
        private const val MeterUpdateMillis = 32L
        private const val FeedbackMessageMillis = 5000L

        fun intent(context: Context, action: String): Intent =
            Intent(context, HearingService::class.java).setAction(action)
    }
}
