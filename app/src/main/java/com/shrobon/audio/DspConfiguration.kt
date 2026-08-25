package com.shrobon.audio

data class DspConfiguration(
    val hearingGain: Float,
    val speechEqualizerEnabled: Boolean,
    val volumeBoosterEnabled: Boolean,
    val boosterGain: Float,
    val leftGain: Float,
    val rightGain: Float,
    val balance: Float,
    val noiseSuppressionLevel: Float = 0.85f,
    val distantVoiceBoost: Float = 1.5f,
    val noiseGateThreshold: Float = 0.008f,
    val speechClarityBoost: Float = 4.5f,
) {
    fun sanitized(): DspConfiguration {
        val safeBoosterGain = boosterGain
            .takeIf(Float::isFinite)
            ?.coerceIn(1f, AudioSafetyPolicy.boosterGain(true, Int.MAX_VALUE, true))
            ?: 1f
        return copy(
            hearingGain = hearingGain.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f,
            boosterGain = if (volumeBoosterEnabled) safeBoosterGain else 1f,
            leftGain = leftGain.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f,
            rightGain = rightGain.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f,
            balance = balance.takeIf(Float::isFinite)?.coerceIn(-1f, 1f) ?: 0f,
            noiseSuppressionLevel = noiseSuppressionLevel.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.85f,
            distantVoiceBoost = distantVoiceBoost.takeIf(Float::isFinite)?.coerceIn(1f, 3f) ?: 1.5f,
            noiseGateThreshold = noiseGateThreshold.takeIf(Float::isFinite)?.coerceIn(0f, 0.05f) ?: 0.008f,
            speechClarityBoost = speechClarityBoost.takeIf(Float::isFinite)?.coerceIn(1f, 8f) ?: 4.5f,
        )
    }

    companion object {
        fun fromControls(
            hearingVolume: Int,
            speechEqualizerEnabled: Boolean,
            volumeBoosterEnabled: Boolean,
            volumeBoosterLevel: Int,
            extendedGainEnabled: Boolean,
            leftVolume: Int,
            rightVolume: Int,
            balance: Int,
            noiseSuppressionLevel: Int = 85,
            distantVoiceBoost: Int = 150,
            noiseGateThreshold: Int = 8,
            speechClarityBoost: Int = 45,
        ) = DspConfiguration(
            hearingGain = AudioSafetyPolicy.volumeToGain(hearingVolume),
            speechEqualizerEnabled = speechEqualizerEnabled,
            volumeBoosterEnabled = volumeBoosterEnabled,
            boosterGain = AudioSafetyPolicy.hearingVolumeBoosterGain(
                volume = hearingVolume,
                boosterEnabled = volumeBoosterEnabled,
                boosterLevel = volumeBoosterLevel,
                extendedGainEnabled = extendedGainEnabled,
            ),
            leftGain = leftVolume.coerceIn(0, 100) / 100f,
            rightGain = rightVolume.coerceIn(0, 100) / 100f,
            balance = balance.coerceIn(-100, 100) / 100f,
            noiseSuppressionLevel = noiseSuppressionLevel.coerceIn(0, 100) / 100f,
            distantVoiceBoost = distantVoiceBoost.coerceIn(100, 300) / 100f,
            noiseGateThreshold = noiseGateThreshold.coerceIn(0, 50) / 1000f,
            speechClarityBoost = speechClarityBoost.coerceIn(10, 80) / 10f,
        ).sanitized()
    }
}
