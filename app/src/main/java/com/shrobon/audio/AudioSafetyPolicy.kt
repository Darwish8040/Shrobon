package com.shrobon.audio

object AudioSafetyPolicy {
    const val LimiterCeiling = 0.85f
    const val FadeDurationMillis = 120
    const val InitialBoosterLevel = 1
    const val NormalBoosterMaxLevel = 3
    const val ExtendedBoosterMaxLevel = 5
    const val StandardMaximumVolume = 100
    const val ExtendedMaximumVolume = 200
    const val FeedbackDetectionMillis = 200
    const val FeedbackMuteMillis = 1500

    private val BoosterGains = floatArrayOf(1.15f, 1.3f, 1.5f, 1.75f, 2f)

    fun volumeToGain(volume: Int): Float =
        volume.coerceIn(0, StandardMaximumVolume) / StandardMaximumVolume.toFloat()

    fun maximumBoosterLevel(extendedGainEnabled: Boolean): Int =
        if (extendedGainEnabled) ExtendedBoosterMaxLevel else NormalBoosterMaxLevel

    fun sanitizeBoosterLevel(level: Int, extendedGainEnabled: Boolean): Int = level.coerceIn(
        InitialBoosterLevel,
        maximumBoosterLevel(extendedGainEnabled),
    )

    fun boosterGain(
        enabled: Boolean,
        level: Int,
        extendedGainEnabled: Boolean,
    ): Float = if (enabled) {
        BoosterGains[sanitizeBoosterLevel(level, extendedGainEnabled) - 1]
    } else {
        1f
    }

    fun maximumHearingVolume(
        boosterEnabled: Boolean,
        boosterLevel: Int,
        extendedGainEnabled: Boolean,
    ): Int = if (boosterEnabled) {
        (boosterGain(true, boosterLevel, extendedGainEnabled) * StandardMaximumVolume)
            .toInt()
            .coerceAtMost(ExtendedMaximumVolume)
    } else {
        StandardMaximumVolume
    }

    fun sanitizeHearingVolume(
        volume: Int,
        boosterEnabled: Boolean,
        boosterLevel: Int,
        extendedGainEnabled: Boolean,
    ): Int = volume.coerceIn(
        0,
        maximumHearingVolume(boosterEnabled, boosterLevel, extendedGainEnabled),
    )

    fun hearingVolumeBoosterGain(
        volume: Int,
        boosterEnabled: Boolean,
        boosterLevel: Int,
        extendedGainEnabled: Boolean,
    ): Float {
        if (!boosterEnabled || volume <= StandardMaximumVolume) return 1f
        val safeVolume = sanitizeHearingVolume(
            volume,
            boosterEnabled,
            boosterLevel,
            extendedGainEnabled,
        )
        return safeVolume / StandardMaximumVolume.toFloat()
    }

    fun previewVolume(level: Int, extendedGainEnabled: Boolean): Float {
        val safeLevel = sanitizeBoosterLevel(level, extendedGainEnabled)
        return (0.12f + (safeLevel - 1) * 0.07f).coerceAtMost(0.4f)
    }
}
