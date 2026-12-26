package com.shrobon.audio

import com.shrobon.data.SpeechEnhancementModel
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechEnhancementModelTest {
    @Test
    fun supportedPhonesPreferNiraAndOtherDevicesUseGtcrn() {
        assertEquals(SpeechEnhancementModel.Nira, SpeechEnhancementModel.defaultForSupport(true))
        assertEquals(SpeechEnhancementModel.Gtcrn, SpeechEnhancementModel.defaultForSupport(false))
    }

    @Test
    fun unknownNativeModelUsesExistingDefault() {
        assertEquals(SpeechEnhancementModel.Gtcrn, SpeechEnhancementModel.fromNativeId(-1))
        assertEquals(SpeechEnhancementModel.Gtcrn, SpeechEnhancementModel.fromNativeId(Int.MAX_VALUE))
    }

    @Test
    fun configurationPreservesSelectedModelWhenSanitizing() {
        val configuration = DspConfiguration.fromControls(
            hearingVolume = 75,
            speechEqualizerEnabled = true,
            volumeBoosterEnabled = false,
            volumeBoosterLevel = 1,
            extendedGainEnabled = false,
            leftVolume = 100,
            rightVolume = 100,
            balance = 0,
            speechEnhancementModel = SpeechEnhancementModel.Nira,
        )
        assertEquals(SpeechEnhancementModel.Nira, configuration.sanitized().speechEnhancementModel)
        assertEquals(SpeechEnhancementModel.Nira, SpeechEnhancementModel.fromNativeId(1))
    }
}
