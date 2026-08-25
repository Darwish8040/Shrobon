package com.shrobon.data

import com.shrobon.audio.AudioSafetyPolicy
import org.json.JSONObject

object SettingsTransfer {
    private const val SchemaVersion = 1
    private const val AppId = "Shrobon"

    fun encode(settings: AppSettings): String {
        val safe = sanitize(settings)
        return JSONObject()
            .put("app", AppId)
            .put("schemaVersion", SchemaVersion)
            .put("theme", safe.theme.name)
            .put("textSize", safe.textSize.name)
            .put("highContrast", safe.highContrast)
            .put("hearingVolume", safe.hearingVolume)
            .put("hapticFeedback", safe.hapticFeedback)
            .put("balance", safe.balance)
            .put("leftVolume", safe.leftVolume)
            .put("rightVolume", safe.rightVolume)
            .put("advancedMode", safe.advancedMode)
            .put("language", safe.language.name)
            .put("noiseReductionEnabled", safe.automaticSpeechEnhancement)
            .put("noiseReductionMode", safe.noiseReductionMode.name)
            .put("noiseSuppressionLevel", safe.noiseSuppressionLevel)
            .put("distantVoiceBoost", safe.distantVoiceBoost)
            .put("noiseGateThreshold", safe.noiseGateThreshold)
            .put("speechClarityBoost", safe.speechClarityBoost)
            .put("automaticSpeechEq", safe.automaticSpeechEq)
            .put("manualEqBass", safe.manualEqBass)
            .put("manualEqVoiceClarity", safe.manualEqVoiceClarity)
            .put("manualEqTreble", safe.manualEqTreble)
            .put("voiceFocus", VoiceFocusMode.Wide.name)
            .put("volumeBooster", safe.volumeBooster)
            .put("volumeBoosterLevel", safe.volumeBoosterLevel)
            .put("extendedGain", safe.extendedGain)
            .put("startWhenDeviceConnects", safe.startWhenDeviceConnects)
            .toString(2)
    }

    fun decode(json: String): AppSettings {
        val root = JSONObject(json)
        require(root.optString("app") == AppId) { "Not a Shrobon settings file" }
        require(root.optInt("schemaVersion", -1) == SchemaVersion) {
            "Unsupported settings version"
        }
        val defaults = AppSettings()
        return sanitize(
            defaults.copy(
                theme = root.enumValue("theme", defaults.theme),
                textSize = root.enumValue("textSize", defaults.textSize),
                highContrast = root.booleanValue("highContrast", defaults.highContrast),
                hearingVolume = root.intValue("hearingVolume", defaults.hearingVolume),
                hapticFeedback = root.booleanValue("hapticFeedback", defaults.hapticFeedback),
                balance = root.intValue("balance", defaults.balance),
                leftVolume = root.intValue("leftVolume", defaults.leftVolume),
                rightVolume = root.intValue("rightVolume", defaults.rightVolume),
                advancedMode = root.booleanValue("advancedMode", defaults.advancedMode),
                language = root.enumValue("language", defaults.language),
                automaticSpeechEnhancement = root.booleanValue(
                    "noiseReductionEnabled",
                    defaults.automaticSpeechEnhancement,
                ),
                noiseReductionMode = root.enumValue(
                    "noiseReductionMode",
                    defaults.noiseReductionMode,
                ),
                noiseSuppressionLevel = root.intValue(
                    "noiseSuppressionLevel",
                    defaults.noiseSuppressionLevel,
                ),
                distantVoiceBoost = root.intValue(
                    "distantVoiceBoost",
                    defaults.distantVoiceBoost,
                ),
                noiseGateThreshold = root.intValue(
                    "noiseGateThreshold",
                    defaults.noiseGateThreshold,
                ),
                speechClarityBoost = root.intValue(
                    "speechClarityBoost",
                    defaults.speechClarityBoost,
                ),
                automaticSpeechEq = root.booleanValue(
                    "automaticSpeechEq",
                    defaults.automaticSpeechEq,
                ),
                manualEqBass = root.intValue("manualEqBass", defaults.manualEqBass),
                manualEqVoiceClarity = root.intValue(
                    "manualEqVoiceClarity",
                    defaults.manualEqVoiceClarity,
                ),
                manualEqTreble = root.intValue("manualEqTreble", defaults.manualEqTreble),
                voiceFocus = VoiceFocusMode.Wide,
                volumeBooster = root.booleanValue("volumeBooster", defaults.volumeBooster),
                volumeBoosterLevel = root.intValue(
                    "volumeBoosterLevel",
                    defaults.volumeBoosterLevel,
                ),
                extendedGain = root.booleanValue("extendedGain", defaults.extendedGain),
                startWhenDeviceConnects = root.booleanValue(
                    "startWhenDeviceConnects",
                    defaults.startWhenDeviceConnects,
                ),
            ),
        )
    }

    fun sanitize(settings: AppSettings): AppSettings {
        val boosterLevel = AudioSafetyPolicy.sanitizeBoosterLevel(
            settings.volumeBoosterLevel,
            settings.extendedGain,
        )
        return settings.copy(
            hearingVolume = AudioSafetyPolicy.sanitizeHearingVolume(
                settings.hearingVolume,
                settings.volumeBooster,
                boosterLevel,
                settings.extendedGain,
            ),
            balance = settings.balance.coerceIn(-100, 100),
            leftVolume = settings.leftVolume.coerceIn(0, 100),
            rightVolume = settings.rightVolume.coerceIn(0, 100),
            preferredMicrophoneDeviceKey = null,
            preferredOutputDeviceKey = null,
            devicePreferences = emptySet(),
            warningAcknowledgements = emptySet(),
            noiseSuppressionLevel = settings.noiseSuppressionLevel.coerceIn(0, 100),
            distantVoiceBoost = settings.distantVoiceBoost.coerceIn(100, 300),
            noiseGateThreshold = settings.noiseGateThreshold.coerceIn(0, 50),
            speechClarityBoost = settings.speechClarityBoost.coerceIn(10, 80),
            manualEqBass = settings.manualEqBass.coerceIn(-6, 6),
            manualEqVoiceClarity = settings.manualEqVoiceClarity.coerceIn(-6, 6),
            manualEqTreble = settings.manualEqTreble.coerceIn(-6, 6),
            voiceFocus = VoiceFocusMode.Wide,
            volumeBoosterLevel = boosterLevel,
        )
    }

    fun applyImportSafety(settings: AppSettings): AppSettings = sanitize(
        settings.copy(extendedGain = false),
    )

    private inline fun <reified T : Enum<T>> JSONObject.enumValue(key: String, default: T): T {
        val stored = optString(key, default.name)
        return enumValues<T>().firstOrNull { it.name == stored } ?: default
    }

    private fun JSONObject.booleanValue(key: String, default: Boolean): Boolean =
        if (has(key)) getBoolean(key) else default

    private fun JSONObject.intValue(key: String, default: Int): Int =
        if (has(key)) getInt(key) else default
}
