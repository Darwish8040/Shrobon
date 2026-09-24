package com.shrobon.data

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey

// Gain controls use tenths of a dB; frequencies use Hz.
enum class SpeechTuningControl(val keyName: String, val defaultValue: Int, val range: IntRange, val step: Int) {
    Suppression("noise_suppression_level", 85, 0..100, 5),
    PresenceGain("presence_gain_db", 35, 0..60, 5),
    PresenceFrequency("presence_frequency_hz", 2400, 2000..4000, 100),
    LowMidCut("low_mid_cut_db", 0, 0..60, 5),
    LowMidFrequency("low_mid_frequency_hz", 350, 200..500, 25),
    OutputGain("output_gain_db", 0, -120..60, 5);

    internal val key = intPreferencesKey(keyName)
    fun sanitize(value: Int) = value.coerceIn(range)
    internal fun read(preferences: Preferences) = sanitize(preferences[key] ?: defaultValue)
    fun value(settings: AppSettings): Int = when (this) {
        Suppression -> settings.noiseSuppressionLevel
        PresenceGain -> settings.presenceGainDb
        PresenceFrequency -> settings.presenceFrequencyHz
        LowMidCut -> settings.lowMidCutDb
        LowMidFrequency -> settings.lowMidFrequencyHz
        OutputGain -> settings.outputGainDb
    }
}
