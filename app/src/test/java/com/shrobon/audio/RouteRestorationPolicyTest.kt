package com.shrobon.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRestorationPolicyTest {
    @Test
    fun normalModeAloneDoesNotStartPhoneMicrophoneWhileScoStillOwnsCapture() {
        val policy = RouteRestorationPolicy()
        repeat(20) { assertFalse(policy.isReady(true, false, true)) }
        repeat(3) { assertFalse(policy.isReady(true, true, true)) }
        assertTrue(policy.isReady(true, true, true))
    }

    @Test
    fun temporaryA2dpDisappearanceRestartsStabilityWindow() {
        val policy = RouteRestorationPolicy()
        repeat(3) { assertFalse(policy.isReady(true, true, true)) }
        assertFalse(policy.isReady(true, true, false))
        repeat(3) { assertFalse(policy.isReady(true, true, true)) }
        assertTrue(policy.isReady(true, true, true))
    }

    @Test
    fun modeMustAlsoRemainRestored() {
        val policy = RouteRestorationPolicy()
        repeat(5) { assertFalse(policy.isReady(false, true, true)) }
    }
}
