package com.shrobon.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DspConfigurationTest {
    @Test
    fun controlsMapToBoundedNativeGains() {
        val configuration = DspConfiguration.fromControls(
            hearingVolume = 140,
            speechEqualizerEnabled = true,
            volumeBoosterEnabled = true,
            volumeBoosterLevel = Int.MAX_VALUE,
            extendedGainEnabled = false,
            leftVolume = -20,
            rightVolume = 64,
            balance = -150,
            noiseSuppressionLevel = 90,
            distantVoiceBoost = 200,
            noiseGateThreshold = 15,
            speechClarityBoost = 50,
        )

        assertEquals(1f, configuration.hearingGain)
        assertEquals(0f, configuration.leftGain)
        assertEquals(0.64f, configuration.rightGain)
        assertEquals(-1f, configuration.balance)
        assertTrue(configuration.speechEqualizerEnabled)
        assertTrue(configuration.volumeBoosterEnabled)
        assertEquals(1.4f, configuration.boosterGain)
        assertEquals(0.90f, configuration.noiseSuppressionLevel, 0.001f)
        assertEquals(2.0f, configuration.distantVoiceBoost, 0.001f)
        assertEquals(0.015f, configuration.noiseGateThreshold, 0.0001f)
        assertEquals(5.0f, configuration.speechClarityBoost, 0.001f)
    }

    @Test
    fun nonFiniteValuesAreMutedOrCentered() {
        val configuration = DspConfiguration(
            hearingGain = Float.NaN,
            speechEqualizerEnabled = false,
            volumeBoosterEnabled = true,
            boosterGain = Float.POSITIVE_INFINITY,
            leftGain = Float.POSITIVE_INFINITY,
            rightGain = Float.NEGATIVE_INFINITY,
            balance = Float.NaN,
            noiseSuppressionLevel = Float.NaN,
            distantVoiceBoost = Float.POSITIVE_INFINITY,
            noiseGateThreshold = Float.NaN,
            speechClarityBoost = Float.NaN,
        ).sanitized()

        assertEquals(0f, configuration.hearingGain)
        assertEquals(0f, configuration.leftGain)
        assertEquals(0f, configuration.rightGain)
        assertEquals(0f, configuration.balance)
        assertFalse(configuration.speechEqualizerEnabled)
        assertTrue(configuration.volumeBoosterEnabled)
        assertEquals(1f, configuration.boosterGain)
        assertEquals(0.85f, configuration.noiseSuppressionLevel, 0.001f)
        assertEquals(1.5f, configuration.distantVoiceBoost, 0.001f)
        assertEquals(0.008f, configuration.noiseGateThreshold, 0.0001f)
        assertEquals(4.5f, configuration.speechClarityBoost, 0.001f)
    }
}
