package com.shrobon.audio

internal class AudioDeviceAutoStartPolicy {
    private var observedHeadphones: Set<String>? = null

    fun shouldStart(
        connectedHeadphones: Set<String>,
        enabled: Boolean,
        appInForeground: Boolean,
        sessionState: HearingSessionState,
    ): Boolean {
        val previous = observedHeadphones
        observedHeadphones = connectedHeadphones
        if (previous == null) return false

        val canStart = sessionState == HearingSessionState.OFF ||
            sessionState == HearingSessionState.ERROR
        return enabled && appInForeground && canStart &&
            (connectedHeadphones - previous).isNotEmpty()
    }
}
