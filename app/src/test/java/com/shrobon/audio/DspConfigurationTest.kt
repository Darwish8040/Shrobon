package com.shrobon.audio

import com.shrobon.data.SpeechEnhancementModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DspConfigurationTest {
    @Test
    fun niraUsesRequestedVolumeAndIgnoresOtherSavedTuning() {
        val nira = DspConfiguration.fromControls(
            hearingVolume = 300, speechEqualizerEnabled = false,
            volumeBoosterEnabled = true, volumeBoosterLevel = 5,
            extendedGainEnabled = true, leftVolume = 10, rightVolume = 30, balance = 90,
            noiseSuppressionLevel = 92, distantVoiceBoost = 400, speechClarityBoost = 20,
            presenceGainDb = 60, presenceFrequencyHz = 4000, lowMidCutDb = 60,
            lowMidFrequencyHz = 500, outputGainDb = 60,
            speechEnhancementModel = SpeechEnhancementModel.Nira,
        )
        assertEquals(0.92f, nira.noiseSuppressionLevel, 0.001f)
        assertTrue(nira.speechEqualizerEnabled)
        assertTrue(nira.volumeBoosterEnabled)
        assertEquals(1f, nira.hearingGain)
        assertEquals(3f, nira.boosterGain)
        assertEquals(1f, nira.leftGain)
        assertEquals(1f, nira.rightGain)
        assertEquals(0f, nira.balance)
        assertEquals(1f, nira.distantVoiceBoost)
        assertEquals(1f, nira.speechClarityBoost)
        assertEquals(0f, nira.presenceGainDb)
        assertEquals(0f, nira.lowMidCutDb)
        assertEquals(0f, nira.outputGainDb)
        assertEquals(nira, nira.sanitized())
        val muted = nira.copy(outputMutedForSafety = true).sanitized()
        assertEquals(0f, muted.hearingGain)
        assertFalse(muted.volumeBoosterEnabled)
        assertEquals(1f, muted.boosterGain)
        assertEquals(0f, muted.sanitized().hearingGain)
        assertEquals(1f, nira.copy(volumeBoosterEnabled = false, boosterGain = Float.NaN).sanitized().boosterGain)
        assertEquals(0.90f, nira.copy(noiseSuppressionLevel = Float.NaN).sanitized().noiseSuppressionLevel)
        assertEquals(0f, nira.copy(noiseSuppressionLevel = -1f).sanitized().noiseSuppressionLevel)
        assertEquals(1f, nira.copy(noiseSuppressionLevel = 2f).sanitized().noiseSuppressionLevel)
    }

    @Test
    fun niraVolumeCoversMuteThroughThreeHundredPercentWithoutOtherBoosts() {
        for (volume in listOf(-1, 0, 25, 75, 100, 150, 300, 400)) {
            val config = DspConfiguration.fromControls(
                hearingVolume = volume, speechEqualizerEnabled = false,
                volumeBoosterEnabled = false, volumeBoosterLevel = 1,
                extendedGainEnabled = false, leftVolume = 10, rightVolume = 20, balance = 90,
                speechEnhancementModel = SpeechEnhancementModel.Nira,
            )
            assertEquals(volume.coerceIn(0, 300) / 100f, config.hearingGain * config.boosterGain, 0.001f)
            assertEquals(0.90f, config.noiseSuppressionLevel, 0.001f)
            assertEquals(config, config.sanitized())
            assertEquals(0f, config.copy(outputMutedForSafety = true).sanitized().hearingGain)
            assertEquals(1f, config.leftGain)
            assertEquals(1f, config.rightGain)
            assertEquals(0f, config.balance)
        }
    }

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
        assertEquals(2.0f, configuration.speechClarityBoost, 0.001f)
    }

    @Test
    fun threeHundredPercentReachesNativeConfiguration() {
        val configuration = DspConfiguration.fromControls(
            hearingVolume = 300,
            speechEqualizerEnabled = true,
            volumeBoosterEnabled = true,
            volumeBoosterLevel = 5,
            extendedGainEnabled = false,
            leftVolume = 100,
            rightVolume = 100,
            balance = 0,
        )
        assertEquals(1f, configuration.hearingGain)
        assertEquals(3f, configuration.boosterGain)
        assertEquals(3f, configuration.copy(boosterGain = 100f).sanitized().boosterGain)
        assertEquals(1f, configuration.copy(volumeBoosterEnabled = false).sanitized().boosterGain)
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
            speechClarityBoost = Float.NaN,
        ).sanitized()

        assertEquals(0f, configuration.hearingGain)
        assertEquals(0f, configuration.leftGain)
        assertEquals(0f, configuration.rightGain)
        assertEquals(0f, configuration.balance)
        assertFalse(configuration.speechEqualizerEnabled)
        assertTrue(configuration.volumeBoosterEnabled)
        assertEquals(1f, configuration.boosterGain)
        assertEquals(0.90f, configuration.noiseSuppressionLevel, 0.001f)
        assertEquals(3.0f, configuration.distantVoiceBoost, 0.001f)
        assertEquals(1.5f, configuration.speechClarityBoost, 0.001f)
    }
    @Test
    fun speechTuningUnitsAndLimitsReachTheNativeConfiguration() {
        val configuration = DspConfiguration.fromControls(
            hearingVolume = 75, speechEqualizerEnabled = false,
            volumeBoosterEnabled = false, volumeBoosterLevel = 1,
            extendedGainEnabled = false, leftVolume = 100, rightVolume = 100, balance = 0,
            presenceGainDb = 45, presenceFrequencyHz = 3200,
            lowMidCutDb = 25, lowMidFrequencyHz = 275, outputGainDb = -35,
        )
        assertEquals(4.5f, configuration.presenceGainDb)
        assertEquals(3200f, configuration.presenceFrequencyHz)
        assertEquals(2.5f, configuration.lowMidCutDb)
        assertEquals(275f, configuration.lowMidFrequencyHz)
        assertEquals(-3.5f, configuration.outputGainDb)
        assertFalse(configuration.speechEqualizerEnabled)
        val invalid = configuration.copy(
            presenceGainDb = Float.NaN, presenceFrequencyHz = Float.POSITIVE_INFINITY,
            lowMidCutDb = Float.NaN, lowMidFrequencyHz = Float.NaN, outputGainDb = Float.NaN,
        ).sanitized()
        assertEquals(3.5f, invalid.presenceGainDb)
        assertEquals(2400f, invalid.presenceFrequencyHz)
        assertEquals(0f, invalid.lowMidCutDb)
        assertEquals(350f, invalid.lowMidFrequencyHz)
        assertEquals(0f, invalid.outputGainDb)
        val extremes = configuration.copy(
            presenceGainDb = 100f, presenceFrequencyHz = -1f, lowMidCutDb = -10f,
            lowMidFrequencyHz = 10000f, outputGainDb = 100f,
        ).sanitized()
        assertEquals(6f, extremes.presenceGainDb)
        assertEquals(2000f, extremes.presenceFrequencyHz)
        assertEquals(0f, extremes.lowMidCutDb)
        assertEquals(500f, extremes.lowMidFrequencyHz)
        assertEquals(6f, extremes.outputGainDb)
    }
}
