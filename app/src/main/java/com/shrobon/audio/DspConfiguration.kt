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
    val distantVoiceBoost: Float = 3.0f,
    val speechClarityBoost: Float = 1.5f,
    val presenceGainDb: Float = 3.5f,
    val presenceFrequencyHz: Float = 2400f,
    val lowMidCutDb: Float = 0f,
    val lowMidFrequencyHz: Float = 350f,
    val outputGainDb: Float = 0f,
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
            distantVoiceBoost = distantVoiceBoost.takeIf(Float::isFinite)?.coerceIn(1f, 4f) ?: 3f,
            speechClarityBoost = speechClarityBoost.takeIf(Float::isFinite)?.coerceIn(1f, 2f) ?: 1.5f,
            presenceGainDb = presenceGainDb.takeIf(Float::isFinite)?.coerceIn(0f, 6f) ?: 3.5f,
            presenceFrequencyHz = presenceFrequencyHz.takeIf(Float::isFinite)?.coerceIn(2000f, 4000f) ?: 2400f,
            lowMidCutDb = lowMidCutDb.takeIf(Float::isFinite)?.coerceIn(0f, 6f) ?: 0f,
            lowMidFrequencyHz = lowMidFrequencyHz.takeIf(Float::isFinite)?.coerceIn(200f, 500f) ?: 350f,
            outputGainDb = outputGainDb.takeIf(Float::isFinite)?.coerceIn(-12f, 6f) ?: 0f,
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
            distantVoiceBoost: Int = 300,
            speechClarityBoost: Int = 15,
            presenceGainDb: Int = 35,
            presenceFrequencyHz: Int = 2400,
            lowMidCutDb: Int = 0,
            lowMidFrequencyHz: Int = 350,
            outputGainDb: Int = 0,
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
            distantVoiceBoost = distantVoiceBoost.coerceIn(100, 400) / 100f,
            speechClarityBoost = speechClarityBoost.coerceIn(10, 20) / 10f,
            presenceGainDb = presenceGainDb.coerceIn(0, 60) / 10f,
            presenceFrequencyHz = presenceFrequencyHz.coerceIn(2000, 4000).toFloat(),
            lowMidCutDb = lowMidCutDb.coerceIn(0, 60) / 10f,
            lowMidFrequencyHz = lowMidFrequencyHz.coerceIn(200, 500).toFloat(),
            outputGainDb = outputGainDb.coerceIn(-120, 60) / 10f,
        ).sanitized()
    }
}
