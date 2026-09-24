package com.shrobon.data

data class AppSettings(
    val theme: ThemePreference = ThemePreference.System,
    val textSize: TextSizePreference = TextSizePreference.ExtraLarge,
    val highContrast: Boolean = false,
    val hearingVolume: Int = 75,
    val hapticFeedback: Boolean = false,
    val balance: Int = 0,
    val leftVolume: Int = 100,
    val rightVolume: Int = 100,
    val preferredMicrophoneDeviceKey: String? = null,
    val preferredOutputDeviceKey: String? = null,
    val advancedMode: Boolean = false,
    val language: LanguagePreference = LanguagePreference.System,
    val devicePreferences: Set<String> = emptySet(),
    val warningAcknowledgements: Set<String> = emptySet(),
    val automaticSpeechEnhancement: Boolean = true,
    val noiseSuppressionLevel: Int = 85,
    val distantVoiceBoost: Int = 300,
    val speechClarityBoost: Int = 15,
    val presenceGainDb: Int = 35,
    val presenceFrequencyHz: Int = 2400,
    val lowMidCutDb: Int = 0,
    val lowMidFrequencyHz: Int = 350,
    val outputGainDb: Int = 0,
    val volumeBooster: Boolean = false,
    val volumeBoosterLevel: Int = 1,
    val extendedGain: Boolean = false,
    val startWhenDeviceConnects: Boolean = false,
)

enum class ThemePreference {
    System,
    Light,
    Dark,
}

enum class TextSizePreference(val scale: Float) {
    Normal(1f),
    Large(1.15f),
    ExtraLarge(1.3f),
}

enum class LanguagePreference(val languageTag: String?) {
    System(null),
    EnglishUS("en-US"),
    EnglishUK("en-GB"),
    Bengali("bn"),
    Hindi("hi"),
    SimplifiedChinese("zh-CN"),
    TraditionalChinese("zh-TW"),
    Italian("it"),
    Spanish("es"),
    Arabic("ar"),
    Turkish("tr"),
    Afrikaans("af"),
    Japanese("ja"),
    Korean("ko"),
    Russian("ru"),
    ;

    companion object {
        fun fromSaved(name: String?): LanguagePreference {
            return when (name) {
                "English", "EnglishUS" -> EnglishUS
                "EnglishUK" -> EnglishUK
                "Bengali" -> Bengali
                "Hindi" -> Hindi
                "SimplifiedChinese" -> SimplifiedChinese
                "TraditionalChinese" -> TraditionalChinese
                "Italian" -> Italian
                "Spanish" -> Spanish
                "Arabic" -> Arabic
                "Turkish" -> Turkish
                "Afrikaans" -> Afrikaans
                "Japanese" -> Japanese
                "Korean" -> Korean
                "Russian" -> Russian
                else -> System
            }
        }
    }
}

object WarningAcknowledgement {
    const val BackgroundBatteryGuidance = "background_battery_guidance"

    fun bluetoothLatency(deviceKey: String) = "bluetooth_latency:$deviceKey"
}
