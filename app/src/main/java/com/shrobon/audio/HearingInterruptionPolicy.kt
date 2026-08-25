package com.shrobon.audio

internal enum class HearingInterruption {
    MEDIA,
    CALL,
    MICROPHONE,
    THERMAL,
}

internal class HearingInterruptionPolicy {
    private val interruptions = mutableSetOf<HearingInterruption>()

    var userWantsHearing: Boolean = false
        private set

    val pauseState: HearingSessionState?
        get() = when {
            HearingInterruption.THERMAL in interruptions -> HearingSessionState.PAUSED_THERMAL
            HearingInterruption.CALL in interruptions -> HearingSessionState.PAUSED_CALL
            HearingInterruption.MICROPHONE in interruptions ->
                HearingSessionState.PAUSED_MIC_CONFLICT
            HearingInterruption.MEDIA in interruptions -> HearingSessionState.PAUSED_MEDIA
            else -> null
        }

    val shouldRunAudio: Boolean
        get() = userWantsHearing && interruptions.isEmpty()

    val shouldRetryMicrophone: Boolean
        get() = userWantsHearing && interruptions == setOf(HearingInterruption.MICROPHONE)

    fun requestStart() {
        userWantsHearing = true
        interruptions -= HearingInterruption.MEDIA
        interruptions -= HearingInterruption.MICROPHONE
    }

    fun requestPause() {
        userWantsHearing = false
    }

    fun setInterruption(interruption: HearingInterruption, present: Boolean): Boolean {
        return if (present) interruptions.add(interruption) else interruptions.remove(interruption)
    }
}
