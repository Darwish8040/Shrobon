package com.shrobon.audio

internal object AudioRouteRestartPolicy {
    fun shouldRestart(
        state: HearingSessionState,
        previousInputDeviceId: Int,
        previousOutputDeviceId: Int,
        requestedInputDeviceId: Int,
        requestedOutputDeviceId: Int,
    ): Boolean = when {
        state == HearingSessionState.DEVICE_DISCONNECTED -> true
        !state.isStartingOrPassingAudio -> false
        else -> previousInputDeviceId != requestedInputDeviceId ||
            previousOutputDeviceId != requestedOutputDeviceId
    }
}
