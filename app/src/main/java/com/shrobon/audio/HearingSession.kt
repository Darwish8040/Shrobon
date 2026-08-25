package com.shrobon.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HearingSessionState {
    OFF,
    STARTING,
    ACTIVE,
    PAUSED_USER,
    PAUSED_MEDIA,
    PAUSED_CALL,
    PAUSED_MIC_CONFLICT,
    PAUSED_THERMAL,
    DEVICE_DISCONNECTED,
    ERROR,
    ;

    val isPassingAudio: Boolean
        get() = this == ACTIVE

    val isStartingOrPassingAudio: Boolean
        get() = this == STARTING || isPassingAudio

    val keepsServiceAlive: Boolean
        get() = this != OFF && this != ERROR
}

enum class HearingSessionError {
    MICROPHONE_PERMISSION,
    HEADPHONES_REQUIRED,
    AUDIO_ENGINE,
}

data class HearingSessionSnapshot(
    val state: HearingSessionState = HearingSessionState.OFF,
    val error: HearingSessionError? = null,
    val sampleRate: Int? = null,
    val actualInputDeviceId: Int? = null,
    val actualOutputDeviceId: Int? = null,
    val inputLevel: Float = 0f,
    val routeFallback: Boolean = false,
    val feedbackDetected: Boolean = false,
)

object HearingSession {
    private val mutableSnapshot = MutableStateFlow(HearingSessionSnapshot())
    val snapshot: StateFlow<HearingSessionSnapshot> = mutableSnapshot.asStateFlow()

    internal fun update(
        state: HearingSessionState,
        error: HearingSessionError? = null,
        sampleRate: Int? = null,
        actualInputDeviceId: Int? = null,
        actualOutputDeviceId: Int? = null,
        routeFallback: Boolean = false,
    ) {
        mutableSnapshot.value = HearingSessionSnapshot(
            state = state,
            error = error,
            sampleRate = sampleRate,
            actualInputDeviceId = actualInputDeviceId,
            actualOutputDeviceId = actualOutputDeviceId,
            routeFallback = routeFallback,
        )
    }

    internal fun updateTelemetry(level: Float, feedbackDetected: Boolean) {
        val current = mutableSnapshot.value
        if (!current.state.isPassingAudio) return
        val safeLevel = if (level < 0.002f) 0f else level.coerceIn(0f, 1f)
        if (
            current.inputLevel == safeLevel &&
            current.feedbackDetected == feedbackDetected
        ) return
        if (
            safeLevel > 0f &&
            kotlin.math.abs(current.inputLevel - safeLevel) < 0.004f &&
            current.feedbackDetected == feedbackDetected
        ) return
        mutableSnapshot.value = current.copy(
            inputLevel = safeLevel,
            feedbackDetected = feedbackDetected,
        )
    }

    fun reportMicrophonePermissionDenied() {
        update(HearingSessionState.ERROR, HearingSessionError.MICROPHONE_PERMISSION)
    }

    fun reportDeviceDisconnected() {
        update(HearingSessionState.DEVICE_DISCONNECTED)
    }

    fun reportHeadphonesRequired() {
        update(HearingSessionState.ERROR, HearingSessionError.HEADPHONES_REQUIRED)
    }

    internal fun reportHeadphonesDisconnected() {
        update(HearingSessionState.DEVICE_DISCONNECTED, HearingSessionError.HEADPHONES_REQUIRED)
    }
}
