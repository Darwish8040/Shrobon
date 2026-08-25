package com.shrobon.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HearingInterruptionPolicyTest {
    @Test
    fun mediaResumesOnlyWhenTheUserPreviouslyStartedHearing() {
        val policy = HearingInterruptionPolicy()

        policy.setInterruption(HearingInterruption.MEDIA, true)
        assertFalse(policy.shouldRunAudio)

        policy.requestStart()
        assertTrue(policy.shouldRunAudio)
        policy.setInterruption(HearingInterruption.MEDIA, true)
        assertEquals(HearingSessionState.PAUSED_MEDIA, policy.pauseState)

        policy.setInterruption(HearingInterruption.MEDIA, false)
        assertTrue(policy.shouldRunAudio)

        policy.requestPause()
        policy.setInterruption(HearingInterruption.MEDIA, true)
        policy.setInterruption(HearingInterruption.MEDIA, false)
        assertFalse(policy.shouldRunAudio)
        assertNull(policy.pauseState)
    }

    @Test
    fun higherPriorityInterruptionsPreventAnEarlyResume() {
        val policy = HearingInterruptionPolicy()
        policy.requestStart()

        policy.setInterruption(HearingInterruption.MEDIA, true)
        policy.setInterruption(HearingInterruption.CALL, true)
        policy.setInterruption(HearingInterruption.THERMAL, true)
        assertEquals(HearingSessionState.PAUSED_THERMAL, policy.pauseState)

        policy.setInterruption(HearingInterruption.THERMAL, false)
        assertEquals(HearingSessionState.PAUSED_CALL, policy.pauseState)
        policy.setInterruption(HearingInterruption.CALL, false)
        assertEquals(HearingSessionState.PAUSED_MEDIA, policy.pauseState)
        assertFalse(policy.shouldRunAudio)
    }

    @Test
    fun microphoneRetryWaitsForOtherInterruptionsToClear() {
        val policy = HearingInterruptionPolicy()
        policy.requestStart()
        policy.setInterruption(HearingInterruption.MICROPHONE, true)
        assertTrue(policy.shouldRetryMicrophone)

        policy.setInterruption(HearingInterruption.CALL, true)
        assertFalse(policy.shouldRetryMicrophone)
    }
}
