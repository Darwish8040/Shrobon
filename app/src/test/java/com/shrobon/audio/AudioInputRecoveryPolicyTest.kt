package com.shrobon.audio

import com.shrobon.audio.AudioInputRecoveryPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioInputRecoveryPolicyTest {
    @Test
    fun firstCheckStartsAFullGracePeriod() {
        val policy = AudioInputRecoveryPolicy()

        assertEquals(Decision.Healthy, policy.check(0, 10_000))
        assertEquals(Decision.Healthy, policy.check(0, 12_499))
        assertEquals(Decision.Restart, policy.check(0, 12_500))
    }

    @Test
    fun advancingQuietFramesResetTheStallDeadline() {
        val policy = AudioInputRecoveryPolicy(stallTimeoutMillis = 100)

        assertEquals(Decision.Healthy, policy.check(0, 0))
        assertEquals(Decision.Healthy, policy.check(480, 99))
        assertEquals(Decision.Healthy, policy.check(960, 198))
        assertEquals(Decision.Healthy, policy.check(960, 297))
        assertEquals(Decision.Restart, policy.check(960, 298))
    }

    @Test
    fun stuckCounterAllowsTwoRestartsThenPauses() {
        val policy = AudioInputRecoveryPolicy()

        assertEquals(Decision.Healthy, policy.check(42, 0))
        assertEquals(Decision.Restart, policy.check(42, 2_500))
        assertEquals(Decision.Healthy, policy.check(42, 2_501))
        assertEquals(Decision.Healthy, policy.check(42, 5_000))
        assertEquals(Decision.Restart, policy.check(42, 5_001))
        assertEquals(Decision.Healthy, policy.check(42, 5_002))
        assertEquals(Decision.Pause, policy.check(42, 7_502))
        assertEquals(Decision.Healthy, policy.check(42, 7_503))
        assertEquals(Decision.Pause, policy.check(42, 10_003))
    }

    @Test
    fun streamStartedKeepsTheRetryBudgetEvenWhenFramesProgress() {
        val policy = AudioInputRecoveryPolicy(stallTimeoutMillis = 100)

        assertEquals(Decision.Healthy, policy.check(0, 0))
        assertEquals(Decision.Restart, policy.check(0, 100))
        policy.streamStarted()
        assertEquals(Decision.Healthy, policy.check(0, 101))
        assertEquals(Decision.Healthy, policy.check(480, 200))
        assertEquals(Decision.Restart, policy.check(480, 300))
        policy.streamStarted()
        assertEquals(Decision.Healthy, policy.check(0, 301))
        assertEquals(Decision.Healthy, policy.check(480, 400))
        assertEquals(Decision.Pause, policy.check(480, 500))
    }

    @Test
    fun streamStartedClearsThePreviousDeadline() {
        val policy = AudioInputRecoveryPolicy(stallTimeoutMillis = 100)

        assertEquals(Decision.Healthy, policy.check(42, 1_000))
        assertEquals(Decision.Healthy, policy.check(42, 1_099))
        policy.streamStarted()
        assertEquals(Decision.Healthy, policy.check(42, 1_100))
        assertEquals(Decision.Healthy, policy.check(42, 1_199))
        assertEquals(Decision.Restart, policy.check(42, 1_200))
    }

    @Test
    fun explicitResetAllowsRecoveryAgainAfterTheBudgetIsExhausted() {
        val policy = AudioInputRecoveryPolicy(stallTimeoutMillis = 100, maximumRestarts = 1)

        assertEquals(Decision.Healthy, policy.check(0, 0))
        assertEquals(Decision.Restart, policy.check(0, 100))
        assertEquals(Decision.Healthy, policy.check(0, 101))
        assertEquals(Decision.Pause, policy.check(0, 201))
        policy.reset()
        assertEquals(Decision.Healthy, policy.check(0, 202))
        assertEquals(Decision.Restart, policy.check(0, 302))
        assertEquals(Decision.Healthy, policy.check(0, 303))
        assertEquals(Decision.Pause, policy.check(0, 403))
    }

    @Test
    fun lowerFrameCounterIsProgressRatherThanAStall() {
        val policy = AudioInputRecoveryPolicy()

        assertEquals(Decision.Healthy, policy.check(960, 10))
        assertEquals(Decision.Healthy, policy.check(0, 2_499))
        assertEquals(Decision.Healthy, policy.check(0, 4_998))
        assertEquals(Decision.Restart, policy.check(0, 4_999))
    }
}
