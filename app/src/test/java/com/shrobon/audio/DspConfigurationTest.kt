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
            noiseReductionEnabled = true,
            automaticSpeechEqEnabled = false,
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
            manualEqBass = -4,
            manualEqVoiceClarity = 5,
            manualEqTreble = 3,
        )

        assertEquals(1f, configuration.hearingGain)
        assertEquals(0f, configuration.leftGain)
        assertEquals(0.64f, configuration.rightGain)
        assertEquals(-1f, configuration.balance)
        assertTrue(configuration.noiseReductionEnabled)
        assertFalse(configuration.automaticSpeechEqEnabled)
        assertTrue(configuration.volumeBoosterEnabled)
        assertEquals(1.4f, configuration.boosterGain)
        assertEquals(0.90f, configuration.noiseSuppressionLevel, 0.001f)
        assertEquals(2.0f, configuration.distantVoiceBoost, 0.001f)
        assertEquals(0.015f, configuration.noiseGateThreshold, 0.0001f)
        assertEquals(5.0f, configuration.speechClarityBoost, 0.001f)
        assertEquals(-4f, configuration.manualEqBassDb, 0.001f)
        assertEquals(5f, configuration.manualEqVoiceClarityDb, 0.001f)
        assertEquals(3f, configuration.manualEqTrebleDb, 0.001f)
    }

    @Test
    fun nonFiniteValuesAreMutedOrCentered() {
        val configuration = DspConfiguration(
            hearingGain = Float.NaN,
            noiseReductionEnabled = false,
            automaticSpeechEqEnabled = true,
            volumeBoosterEnabled = true,
            boosterGain = Float.POSITIVE_INFINITY,
            leftGain = Float.POSITIVE_INFINITY,
            rightGain = Float.NEGATIVE_INFINITY,
            balance = Float.NaN,
            noiseSuppressionLevel = Float.NaN,
            distantVoiceBoost = Float.POSITIVE_INFINITY,
            noiseGateThreshold = Float.NaN,
            speechClarityBoost = Float.NaN,
            manualEqBassDb = Float.NEGATIVE_INFINITY,
            manualEqVoiceClarityDb = Float.NaN,
            manualEqTrebleDb = Float.POSITIVE_INFINITY,
        ).sanitized()

        assertEquals(0f, configuration.hearingGain)
        assertEquals(0f, configuration.leftGain)
        assertEquals(0f, configuration.rightGain)
        assertEquals(0f, configuration.balance)
        assertFalse(configuration.noiseReductionEnabled)
        assertTrue(configuration.automaticSpeechEqEnabled)
        assertTrue(configuration.volumeBoosterEnabled)
        assertEquals(1f, configuration.boosterGain)
        assertEquals(0.85f, configuration.noiseSuppressionLevel, 0.001f)
        assertEquals(1.5f, configuration.distantVoiceBoost, 0.001f)
        assertEquals(0.008f, configuration.noiseGateThreshold, 0.0001f)
        assertEquals(4.5f, configuration.speechClarityBoost, 0.001f)
        assertEquals(0f, configuration.manualEqBassDb, 0.001f)
        assertEquals(4f, configuration.manualEqVoiceClarityDb, 0.001f)
        assertEquals(0f, configuration.manualEqTrebleDb, 0.001f)
    }
}
