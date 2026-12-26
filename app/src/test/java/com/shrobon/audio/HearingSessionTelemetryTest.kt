package com.shrobon.audio

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class HearingSessionTelemetryTest {
    @Before fun start() = HearingSession.update(HearingSessionState.ACTIVE)
    @After fun stop() = HearingSession.update(HearingSessionState.OFF)

    @Test fun quietChangesReachTheMeterAndSilenceClearsIt() {
        for (level in listOf(0.0005f, 0.001f, 0.002f, 0.003f, 0.001f, 0f)) {
            HearingSession.updateTelemetry(level, false)
            assertEquals(level, HearingSession.snapshot.value.inputLevel, 0f)
        }
    }

    @Test fun inactiveSessionsIgnoreLevels() {
        HearingSession.update(HearingSessionState.PAUSED_USER)
        HearingSession.updateTelemetry(0.5f, true)
        assertEquals(0f, HearingSession.snapshot.value.inputLevel, 0f)
        assertEquals(false, HearingSession.snapshot.value.feedbackDetected)
    }

    @Test fun invalidLevelsAreSilentAndLargeLevelsAreBounded() {
        for (level in listOf(Float.NaN, Float.POSITIVE_INFINITY, -1f)) {
            HearingSession.updateTelemetry(level, false)
            assertEquals(0f, HearingSession.snapshot.value.inputLevel, 0f)
        }
        HearingSession.updateTelemetry(2f, true)
        assertEquals(1f, HearingSession.snapshot.value.inputLevel, 0f)
        assertEquals(true, HearingSession.snapshot.value.feedbackDetected)
    }
}
