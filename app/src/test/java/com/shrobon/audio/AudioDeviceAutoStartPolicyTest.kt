package com.shrobon.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDeviceAutoStartPolicyTest {
    @Test
    fun initialDeviceSnapshotNeverStartsCapture() {
        val policy = AudioDeviceAutoStartPolicy()

        assertFalse(
            policy.shouldStart(
                connectedHeadphones = setOf("wired"),
                enabled = true,
                appInForeground = true,
                sessionState = HearingSessionState.OFF,
            ),
        )
    }

    @Test
    fun newlyConnectedDeviceStartsOnlyWhenEnabledAndForeground() {
        val policy = AudioDeviceAutoStartPolicy()
        policy.shouldStart(emptySet(), false, true, HearingSessionState.OFF)

        assertFalse(
            policy.shouldStart(
                setOf("wired"),
                enabled = false,
                appInForeground = true,
                sessionState = HearingSessionState.OFF,
            ),
        )
        assertFalse(
            policy.shouldStart(
                emptySet(),
                enabled = true,
                appInForeground = false,
                sessionState = HearingSessionState.OFF,
            ),
        )
        assertFalse(
            policy.shouldStart(
                setOf("usb"),
                enabled = true,
                appInForeground = false,
                sessionState = HearingSessionState.OFF,
            ),
        )

        assertTrue(
            policy.shouldStart(
                setOf("usb", "bluetooth"),
                enabled = true,
                appInForeground = true,
                sessionState = HearingSessionState.OFF,
            ),
        )
    }

    @Test
    fun activeSessionIsNeverStartedAgain() {
        val policy = AudioDeviceAutoStartPolicy()
        policy.shouldStart(emptySet(), true, true, HearingSessionState.OFF)

        assertFalse(
            policy.shouldStart(
                setOf("wired"),
                enabled = true,
                appInForeground = true,
                sessionState = HearingSessionState.ACTIVE,
            ),
        )
    }
}
