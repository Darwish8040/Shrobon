package com.shrobon.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSafetyPolicyTest {
    @Test
    fun volumeGainIsAlwaysBounded() {
        assertEquals(0f, AudioSafetyPolicy.volumeToGain(Int.MIN_VALUE))
        assertEquals(0f, AudioSafetyPolicy.volumeToGain(0))
        assertEquals(0.75f, AudioSafetyPolicy.volumeToGain(75))
        assertEquals(1f, AudioSafetyPolicy.volumeToGain(100))
        assertEquals(1f, AudioSafetyPolicy.volumeToGain(Int.MAX_VALUE))
    }

    @Test
    fun limiterAndFadeRemainSafetyConstrained() {
        assertTrue(AudioSafetyPolicy.LimiterCeiling in 0f..1f)
        assertTrue(AudioSafetyPolicy.FadeDurationMillis > 0)
        assertTrue(AudioSafetyPolicy.FeedbackDetectionMillis > 0)
        assertTrue(AudioSafetyPolicy.FeedbackMuteMillis > 0)
    }

    @Test
    fun boosterGainIsFiniteAndExtendedGainRemainsBounded() {
        assertEquals(1f, AudioSafetyPolicy.boosterGain(false, Int.MAX_VALUE, true))
        assertEquals(3f, AudioSafetyPolicy.boosterGain(true, Int.MAX_VALUE, false))
        assertEquals(3f, AudioSafetyPolicy.boosterGain(true, Int.MAX_VALUE, true))
        assertEquals(1, AudioSafetyPolicy.sanitizeBoosterLevel(Int.MIN_VALUE, true))
        assertEquals(5, AudioSafetyPolicy.sanitizeBoosterLevel(Int.MAX_VALUE, false))
        assertEquals(7, AudioSafetyPolicy.sanitizeBoosterLevel(Int.MAX_VALUE, true))
        assertTrue(AudioSafetyPolicy.previewVolume(Int.MAX_VALUE, true) <= 0.4f)
    }

    @Test
    fun boosterUnlocksOnlyItsAcknowledgedVolumeRange() {
        assertEquals(100, AudioSafetyPolicy.maximumHearingVolume(false, 5, true))
        assertEquals(150, AudioSafetyPolicy.maximumHearingVolume(true, 3, false))
        assertEquals(200, AudioSafetyPolicy.maximumHearingVolume(true, 5, true))
        assertEquals(300, AudioSafetyPolicy.maximumHearingVolume(true, 5, false))
        assertEquals(300, AudioSafetyPolicy.maximumHearingVolume(true, 7, true))
        assertEquals(3f, AudioSafetyPolicy.hearingVolumeBoosterGain(500, true, 5, false))
        assertEquals(1f, AudioSafetyPolicy.hearingVolumeBoosterGain(90, true, 3, false))
        assertEquals(1.4f, AudioSafetyPolicy.hearingVolumeBoosterGain(140, true, 3, false))
        assertEquals(1.5f, AudioSafetyPolicy.hearingVolumeBoosterGain(200, true, 3, false))
    }

    @Test
    fun sessionStatesExposeAudioOwnershipExplicitly() {
        assertTrue(HearingSessionState.STARTING.isStartingOrPassingAudio)
        assertTrue(HearingSessionState.ACTIVE.isPassingAudio)
        assertFalse(HearingSessionState.PAUSED_CALL.isPassingAudio)
        assertTrue(HearingSessionState.PAUSED_CALL.keepsServiceAlive)
        assertFalse(HearingSessionState.OFF.keepsServiceAlive)
        assertFalse(HearingSessionState.ERROR.keepsServiceAlive)
    }
}
