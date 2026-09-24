package com.shrobon.data

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import kotlin.math.roundToInt

internal object AutomaticEnhancementMigration : DataMigration<Preferences> {
    private val version = intPreferencesKey("automatic_enhancement_version")
    private val gate = intPreferencesKey("noise_gate_threshold")
    private val suppression = intPreferencesKey("noise_suppression_level")
    private val boost = intPreferencesKey("distant_voice_boost")
    private val clarity = intPreferencesKey("speech_clarity_boost")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        (currentData[version] ?: 0) < 1 || currentData[gate] != null

    override suspend fun migrate(currentData: Preferences): Preferences = apply(currentData)

    internal fun apply(currentData: Preferences): Preferences = currentData.toMutablePreferences().apply {
        remove(gate)
        if ((this[version] ?: 0) < 1) {
            this[suppression] = (this[suppression] ?: 85).coerceIn(0, 100)
            this[boost] = this[boost]?.let { (it.coerceIn(100, 300) * 2).coerceIn(100, 400) } ?: 300
            this[clarity] = this[clarity]?.let { 10 + ((it.coerceIn(10, 80) - 10) / 7f).roundToInt() } ?: 15
        }
        this[version] = 1
    }

    override suspend fun cleanUp() = Unit
}
