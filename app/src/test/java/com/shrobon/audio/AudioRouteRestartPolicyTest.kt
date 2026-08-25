package com.shrobon.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioRouteRestartPolicyTest {
    @Test
    fun activeSessionDoesNotRestartForAnIdenticalRoute() {
        assertFalse(
            AudioRouteRestartPolicy.shouldRestart(
                state = HearingSessionState.ACTIVE,
                previousInputDeviceId = 4,
                previousOutputDeviceId = 8,
                requestedInputDeviceId = 4,
                requestedOutputDeviceId = 8,
            ),
        )
    }

    @Test
    fun activeSessionRestartsForARequestedRouteChange() {
        assertTrue(
            AudioRouteRestartPolicy.shouldRestart(
                state = HearingSessionState.ACTIVE,
                previousInputDeviceId = 4,
                previousOutputDeviceId = 8,
                requestedInputDeviceId = 4,
                requestedOutputDeviceId = 9,
            ),
        )
    }

    @Test
    fun disconnectedSessionRetriesEvenWhenRouteIdsAreUnchanged() {
        assertTrue(
            AudioRouteRestartPolicy.shouldRestart(
                state = HearingSessionState.DEVICE_DISCONNECTED,
                previousInputDeviceId = 4,
                previousOutputDeviceId = 8,
                requestedInputDeviceId = 4,
                requestedOutputDeviceId = 8,
            ),
        )
    }

    @Test
    fun pausedSessionStoresRouteWithoutRestartingAudio() {
        assertFalse(
            AudioRouteRestartPolicy.shouldRestart(
                state = HearingSessionState.PAUSED_USER,
                previousInputDeviceId = 4,
                previousOutputDeviceId = 8,
                requestedInputDeviceId = 5,
                requestedOutputDeviceId = 9,
            ),
        )
    }
}
