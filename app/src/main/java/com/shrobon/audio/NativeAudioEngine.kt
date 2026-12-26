package com.shrobon.audio

import android.content.res.AssetManager
import com.shrobon.diagnostics.DiagnosticLog

class NativeAudioEngine(
    private val listener: Listener,
    assetManager: AssetManager,
) : AutoCloseable {
    private var nativeHandle: Long = nativeCreate(this, assetManager)
    private val streamGate = ServiceCommandGate()

    @Synchronized
    fun start(
        configuration: DspConfiguration,
        defaultSampleRate: Int,
        defaultFramesPerBurst: Int,
        inputDeviceId: Int,
        outputDeviceId: Int,
        communicationRoute: Boolean = false,
        forceCompatibilityMode: Boolean = false,
    ): StartResult {
        val safe = configuration.sanitized()
        val generation = streamGate.next()
        val code = nativeStart(
            nativeHandle,
            safe.hearingGain,
            safe.speechEqualizerEnabled,
            safe.boosterGain,
            safe.leftGain,
            safe.rightGain,
            safe.balance,
            safe.noiseSuppressionLevel,
            safe.distantVoiceBoost,
            safe.speechClarityBoost,
            safe.presenceGainDb,
            safe.presenceFrequencyHz,
            safe.lowMidCutDb,
            safe.lowMidFrequencyHz,
            safe.outputGainDb,
            defaultSampleRate,
            defaultFramesPerBurst,
            inputDeviceId,
            outputDeviceId,
            communicationRoute,
            safe.speechEnhancementModel.nativeId,
            forceCompatibilityMode,
            generation,
        )
        DiagnosticLog.info("native-audio", "start result=$code communication=$communicationRoute compatibility=$forceCompatibilityMode " +
            "model=${safe.speechEnhancementModel} " +
            "requestedInput=$inputDeviceId requestedOutput=$outputDeviceId " +
            "actualInput=${inputDeviceId()} actualOutput=${outputDeviceId()}")
        return when (code) {
            StartActive -> StartResult.Active
            StartRouteFallback -> StartResult.RouteFallback
            StartInputError -> StartResult.InputUnavailable
            StartEnhancementError -> StartResult.EnhancementUnavailable
            else -> StartResult.Error
        }
    }

    @Synchronized
    fun stop() {
        streamGate.next()
        if (nativeHandle != 0L) nativeStop(nativeHandle)
    }

    @Synchronized
    fun setDspConfiguration(configuration: DspConfiguration) {
        if (nativeHandle == 0L) return
        val safe = configuration.sanitized()
        nativeSetDspConfiguration(
            nativeHandle,
            safe.hearingGain,
            safe.speechEqualizerEnabled,
            safe.boosterGain,
            safe.leftGain,
            safe.rightGain,
            safe.balance,
            safe.noiseSuppressionLevel,
            safe.distantVoiceBoost,
            safe.speechClarityBoost,
            safe.presenceGainDb,
            safe.presenceFrequencyHz,
            safe.lowMidCutDb,
            safe.lowMidFrequencyHz,
            safe.outputGainDb,
        )
    }

    @Synchronized
    fun sampleRate(): Int = if (nativeHandle == 0L) 0 else nativeGetSampleRate(nativeHandle)

    @Synchronized
    fun inputDeviceId(): Int = if (nativeHandle == 0L) 0 else {
        nativeGetInputDeviceId(nativeHandle)
    }

    @Synchronized
    fun outputDeviceId(): Int = if (nativeHandle == 0L) 0 else {
        nativeGetOutputDeviceId(nativeHandle)
    }

    @Synchronized
    fun inputLevel(): Float = if (nativeHandle == 0L) 0f else {
        nativeGetInputLevel(nativeHandle).coerceIn(0f, 1f)
    }

    @Synchronized
    fun inputFramesRead(): Long = if (nativeHandle == 0L) 0L else nativeGetInputFramesRead(nativeHandle)

    @Synchronized
    fun consumeFeedbackDetected(): Boolean = nativeHandle != 0L &&
        nativeConsumeFeedbackDetected(nativeHandle)

    @Synchronized
    fun consumeEnhancementFailureDetected(): Boolean = nativeHandle != 0L &&
        nativeConsumeEnhancementFailureDetected(nativeHandle)

    @Synchronized
    fun diagnostics(): LongArray = if (nativeHandle == 0L) longArrayOf() else nativeGetDiagnostics(nativeHandle)

    @Synchronized
    override fun close() {
        streamGate.next()
        val handle = nativeHandle
        nativeHandle = 0L
        if (handle != 0L) nativeDestroy(handle)
    }

    @Suppress("unused")
    private fun onNativeAudioError(code: Int, generation: Long) {
        listener.onNativeAudioError(
            if (code == NativeDisconnected) NativeError.Disconnected else NativeError.Fatal,
            generation,
        )
    }

    @Synchronized
    fun isCurrentStream(generation: Long): Boolean = nativeHandle != 0L && streamGate.isCurrent(generation)

    interface Listener {
        fun onNativeAudioError(error: NativeError, generation: Long)
    }

    enum class StartResult {
        Active,
        RouteFallback,
        InputUnavailable,
        EnhancementUnavailable,
        Error,
    }

    enum class NativeError {
        Disconnected,
        Fatal,
    }

    private external fun nativeCreate(
        callback: NativeAudioEngine,
        assetManager: AssetManager,
    ): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeStart(
        handle: Long,
        hearingGain: Float,
        speechEqualizerEnabled: Boolean,
        boosterGain: Float,
        leftGain: Float,
        rightGain: Float,
        balance: Float,
        noiseSuppressionLevel: Float,
        distantVoiceBoost: Float,
        speechClarityBoost: Float,
        presenceGainDb: Float,
        presenceFrequencyHz: Float,
        lowMidCutDb: Float,
        lowMidFrequencyHz: Float,
        outputGainDb: Float,
        defaultSampleRate: Int,
        defaultFramesPerBurst: Int,
        inputDeviceId: Int,
        outputDeviceId: Int,
        communicationRoute: Boolean,
        speechEnhancementModel: Int,
        forceCompatibilityMode: Boolean,
        generation: Long,
    ): Int
    private external fun nativeStop(handle: Long)
    private external fun nativeSetDspConfiguration(
        handle: Long,
        hearingGain: Float,
        speechEqualizerEnabled: Boolean,
        boosterGain: Float,
        leftGain: Float,
        rightGain: Float,
        balance: Float,
        noiseSuppressionLevel: Float,
        distantVoiceBoost: Float,
        speechClarityBoost: Float,
        presenceGainDb: Float,
        presenceFrequencyHz: Float,
        lowMidCutDb: Float,
        lowMidFrequencyHz: Float,
        outputGainDb: Float,
    )
    private external fun nativeGetSampleRate(handle: Long): Int
    private external fun nativeGetInputDeviceId(handle: Long): Int
    private external fun nativeGetInputFramesRead(handle: Long): Long
    private external fun nativeGetOutputDeviceId(handle: Long): Int
    private external fun nativeGetDiagnostics(handle: Long): LongArray
    private external fun nativeGetInputLevel(handle: Long): Float
    private external fun nativeConsumeFeedbackDetected(handle: Long): Boolean
    private external fun nativeConsumeEnhancementFailureDetected(handle: Long): Boolean

    companion object {
        external fun isNiraSupported(): Boolean

        const val StartActive = 0
        const val StartRouteFallback = 2
        const val StartInputError = -2
        const val StartEnhancementError = -4
        const val NativeDisconnected = 1

        init {
            System.loadLibrary("shrobon_audio")
        }
    }
}
