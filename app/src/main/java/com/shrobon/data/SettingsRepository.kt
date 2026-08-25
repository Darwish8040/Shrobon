package com.shrobon.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import com.shrobon.audio.AudioSafetyPolicy

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shrobon_settings",
)

class SettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map(::toAppSettings)

    suspend fun setTheme(value: ThemePreference) = set(Keys.Theme, value.name)

    suspend fun setTextSize(value: TextSizePreference) = set(Keys.TextSize, value.name)

    suspend fun setHighContrast(value: Boolean) = set(Keys.HighContrast, value)

    suspend fun setHearingVolume(value: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.HearingVolume] = sanitizeHearingVolume(value, preferences)
            saveCurrentOutputProfile(preferences)
        }
    }

    suspend fun setHapticFeedback(value: Boolean) = set(Keys.HapticFeedback, value)

    suspend fun setBalance(value: Int) = updateCurrentOutputProfile(
        balance = value.coerceIn(-100, 100),
    )

    suspend fun setLeftVolume(value: Int) = updateCurrentOutputProfile(
        leftVolume = value.coerceIn(0, 100),
    )

    suspend fun setRightVolume(value: Int) = updateCurrentOutputProfile(
        rightVolume = value.coerceIn(0, 100),
    )

    suspend fun setPreferredMicrophoneDevice(deviceKey: String?) {
        dataStore.edit { preferences ->
            if (deviceKey == null) preferences.remove(Keys.PreferredMicrophoneDeviceKey)
            else preferences[Keys.PreferredMicrophoneDeviceKey] = deviceKey
        }
    }

    suspend fun setPreferredOutputDevice(deviceKey: String?, isPhoneSpeaker: Boolean) {
        dataStore.edit { preferences ->
            saveCurrentOutputProfile(preferences)
            if (deviceKey == null) preferences.remove(Keys.PreferredOutputDeviceKey)
            else preferences[Keys.PreferredOutputDeviceKey] = deviceKey

            val profileKey = deviceKey ?: AutomaticOutputProfileKey
            val profile = preferences[Keys.DevicePreferences]
                .orEmpty()
                .mapNotNull(OutputDeviceProfile::decode)
                .firstOrNull { it.deviceKey == profileKey }
                ?: OutputDeviceProfile(
                    deviceKey = profileKey,
                    volume = if (isPhoneSpeaker) PhoneSpeakerDefaultVolume else DefaultVolume,
                    balance = 0,
                    volumeBooster = false,
                    leftVolume = DefaultChannelVolume,
                    rightVolume = DefaultChannelVolume,
                    volumeBoosterLevel = AudioSafetyPolicy.InitialBoosterLevel,
                    extendedGain = false,
                )
            val safeProfile = profile.copy(
                volumeBoosterLevel = AudioSafetyPolicy.sanitizeBoosterLevel(
                    profile.volumeBoosterLevel,
                    profile.extendedGain,
                ),
            ).let { candidate ->
                candidate.copy(
                    volume = AudioSafetyPolicy.sanitizeHearingVolume(
                        candidate.volume,
                        candidate.volumeBooster,
                        candidate.volumeBoosterLevel,
                        candidate.extendedGain,
                    ),
                )
            }
            preferences[Keys.HearingVolume] = safeProfile.volume
            preferences[Keys.Balance] = profile.balance
            preferences[Keys.VolumeBooster] = safeProfile.volumeBooster
            preferences[Keys.LeftVolume] = profile.leftVolume
            preferences[Keys.RightVolume] = profile.rightVolume
            preferences[Keys.VolumeBoosterLevel] = safeProfile.volumeBoosterLevel
            preferences[Keys.ExtendedGain] = safeProfile.extendedGain
            upsertOutputProfile(preferences, safeProfile)
        }
    }

    suspend fun migratePreferredOutputDevice(deviceKey: String) {
        dataStore.edit { preferences ->
            val currentKey = preferences[Keys.PreferredOutputDeviceKey] ?: return@edit
            if (currentKey == deviceKey) return@edit
            val migratedProfile = currentOutputProfile(preferences, deviceKey)
            preferences[Keys.PreferredOutputDeviceKey] = deviceKey
            upsertOutputProfile(preferences, migratedProfile)
        }
    }

    suspend fun setAdvancedMode(value: Boolean) = set(Keys.AdvancedMode, value)

    suspend fun setLanguage(value: LanguagePreference) = set(Keys.Language, value.name)

    suspend fun setDevicePreferences(value: Set<String>) = set(Keys.DevicePreferences, value)

    suspend fun setWarningAcknowledged(warning: String, acknowledged: Boolean) {
        dataStore.edit { preferences ->
            val updated = preferences[Keys.WarningAcknowledgements].orEmpty().toMutableSet()
            if (acknowledged) updated += warning else updated -= warning
            preferences[Keys.WarningAcknowledgements] = updated
        }
    }

    suspend fun setAutomaticSpeechEnhancement(value: Boolean) =
        set(Keys.AutomaticSpeechEnhancement, value)

    suspend fun setNoiseReductionMode(value: NoiseReductionMode) =
        set(Keys.NoiseReductionMode, value.name)

    suspend fun setNoiseSuppressionLevel(value: Int) =
        set(Keys.NoiseSuppressionLevel, value.coerceIn(0, 100))

    suspend fun setDistantVoiceBoost(value: Int) =
        set(Keys.DistantVoiceBoost, value.coerceIn(100, 300))

    suspend fun setNoiseGateThreshold(value: Int) =
        set(Keys.NoiseGateThreshold, value.coerceIn(0, 50))

    suspend fun setSpeechClarityBoost(value: Int) =
        set(Keys.SpeechClarityBoost, value.coerceIn(10, 80))

    suspend fun setAutomaticSpeechEq(value: Boolean) = set(Keys.AutomaticSpeechEq, value)

    suspend fun setManualEqBass(value: Int) = set(Keys.ManualEqBass, value.coerceIn(-6, 6))

    suspend fun setManualEqVoiceClarity(value: Int) =
        set(Keys.ManualEqVoiceClarity, value.coerceIn(-6, 6))

    suspend fun setManualEqTreble(value: Int) = set(Keys.ManualEqTreble, value.coerceIn(-6, 6))

    suspend fun setVolumeBooster(value: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.VolumeBooster] = value
            preferences[Keys.HearingVolume] = sanitizeHearingVolume(
                preferences[Keys.HearingVolume] ?: DefaultVolume,
                preferences,
            )
            saveCurrentOutputProfile(preferences)
        }
    }

    suspend fun setVolumeBoosterLevel(value: Int) {
        dataStore.edit { preferences ->
            val extendedGain = preferences[Keys.ExtendedGain] ?: false
            preferences[Keys.VolumeBoosterLevel] = AudioSafetyPolicy.sanitizeBoosterLevel(
                value,
                extendedGain,
            )
            preferences[Keys.HearingVolume] = sanitizeHearingVolume(
                preferences[Keys.HearingVolume] ?: DefaultVolume,
                preferences,
            )
            saveCurrentOutputProfile(preferences)
        }
    }

    suspend fun setExtendedGain(value: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.ExtendedGain] = value
            if (!value) {
                preferences[Keys.VolumeBoosterLevel] = AudioSafetyPolicy.sanitizeBoosterLevel(
                    preferences[Keys.VolumeBoosterLevel] ?: AudioSafetyPolicy.InitialBoosterLevel,
                    extendedGainEnabled = false,
                )
            }
            preferences[Keys.HearingVolume] = sanitizeHearingVolume(
                preferences[Keys.HearingVolume] ?: DefaultVolume,
                preferences,
            )
            saveCurrentOutputProfile(preferences)
        }
    }

    suspend fun setStartWhenDeviceConnects(value: Boolean) =
        set(Keys.StartWhenDeviceConnects, value)

    suspend fun importSettings(json: String) {
        val imported = SettingsTransfer.decode(json)
        dataStore.edit { preferences ->
            writeImportedSettings(preferences, imported)
            saveCurrentOutputProfile(preferences)
        }
    }

    suspend fun resetAll() {
        dataStore.edit { it.clear() }
    }

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        dataStore.edit { preferences -> preferences[key] = value }
    }

    private fun toAppSettings(preferences: Preferences): AppSettings {
        val extendedGain = preferences[Keys.ExtendedGain] ?: false
        val volumeBooster = preferences[Keys.VolumeBooster] ?: false
        val boosterLevel = AudioSafetyPolicy.sanitizeBoosterLevel(
            preferences[Keys.VolumeBoosterLevel] ?: AudioSafetyPolicy.InitialBoosterLevel,
            extendedGain,
        )
        return AppSettings(
            theme = preferences.enumValue(Keys.Theme, ThemePreference.System),
            textSize = preferences[Keys.TextSize]?.let { name ->
                runCatching { TextSizePreference.valueOf(name) }.getOrDefault(TextSizePreference.ExtraLarge)
            } ?: TextSizePreference.ExtraLarge,
            highContrast = preferences[Keys.HighContrast] ?: false,
            hearingVolume = AudioSafetyPolicy.sanitizeHearingVolume(
                preferences[Keys.HearingVolume] ?: DefaultVolume,
                volumeBooster,
                boosterLevel,
                extendedGain,
            ),
            hapticFeedback = preferences[Keys.HapticFeedback] ?: false,
            balance = (preferences[Keys.Balance] ?: 0).coerceIn(-100, 100),
            leftVolume = (preferences[Keys.LeftVolume] ?: DefaultChannelVolume).coerceIn(0, 100),
            rightVolume = (preferences[Keys.RightVolume] ?: DefaultChannelVolume).coerceIn(0, 100),
            preferredMicrophoneDeviceKey = preferences[Keys.PreferredMicrophoneDeviceKey],
            preferredOutputDeviceKey = preferences[Keys.PreferredOutputDeviceKey],
            advancedMode = preferences[Keys.AdvancedMode] ?: false,
            language = LanguagePreference.fromSaved(preferences[Keys.Language]),
            devicePreferences = preferences[Keys.DevicePreferences].orEmpty(),
            warningAcknowledgements = preferences[Keys.WarningAcknowledgements].orEmpty(),
            automaticSpeechEnhancement = preferences[Keys.AutomaticSpeechEnhancement] ?: true,
            noiseReductionMode = preferences.enumValue(
                Keys.NoiseReductionMode,
                NoiseReductionMode.Automatic,
            ),
            noiseSuppressionLevel = preferences[Keys.NoiseSuppressionLevel] ?: 85,
            distantVoiceBoost = preferences[Keys.DistantVoiceBoost] ?: 150,
            noiseGateThreshold = preferences[Keys.NoiseGateThreshold] ?: 8,
            speechClarityBoost = preferences[Keys.SpeechClarityBoost] ?: 45,
            automaticSpeechEq = preferences[Keys.AutomaticSpeechEq] ?: true,
            manualEqBass = (preferences[Keys.ManualEqBass] ?: 0).coerceIn(-6, 6),
            manualEqVoiceClarity = (preferences[Keys.ManualEqVoiceClarity] ?: 4).coerceIn(-6, 6),
            manualEqTreble = (preferences[Keys.ManualEqTreble] ?: 0).coerceIn(-6, 6),
            voiceFocus = VoiceFocusMode.Wide,
            volumeBooster = volumeBooster,
            volumeBoosterLevel = boosterLevel,
            extendedGain = extendedGain,
            startWhenDeviceConnects = preferences[Keys.StartWhenDeviceConnects] ?: false,
        )
    }

    private inline fun <reified T : Enum<T>> Preferences.enumValue(
        key: Preferences.Key<String>,
        default: T,
    ): T = this[key]
        ?.let { stored -> enumValues<T>().firstOrNull { it.name == stored } }
        ?: default

    private suspend fun updateCurrentOutputProfile(
        volume: Int? = null,
        balance: Int? = null,
        volumeBooster: Boolean? = null,
        leftVolume: Int? = null,
        rightVolume: Int? = null,
        volumeBoosterLevel: Int? = null,
        extendedGain: Boolean? = null,
    ) {
        dataStore.edit { preferences ->
            volume?.let { preferences[Keys.HearingVolume] = it }
            balance?.let { preferences[Keys.Balance] = it }
            volumeBooster?.let { preferences[Keys.VolumeBooster] = it }
            leftVolume?.let { preferences[Keys.LeftVolume] = it }
            rightVolume?.let { preferences[Keys.RightVolume] = it }
            volumeBoosterLevel?.let { preferences[Keys.VolumeBoosterLevel] = it }
            extendedGain?.let { preferences[Keys.ExtendedGain] = it }
            saveCurrentOutputProfile(preferences)
        }
    }

    private fun saveCurrentOutputProfile(preferences: MutablePreferences) {
        val currentKey = preferences[Keys.PreferredOutputDeviceKey] ?: AutomaticOutputProfileKey
        val extendedGain = preferences[Keys.ExtendedGain] ?: false
        val volumeBooster = preferences[Keys.VolumeBooster] ?: false
        val boosterLevel = AudioSafetyPolicy.sanitizeBoosterLevel(
            preferences[Keys.VolumeBoosterLevel] ?: AudioSafetyPolicy.InitialBoosterLevel,
            extendedGain,
        )
        val profile = OutputDeviceProfile(
            deviceKey = currentKey,
            volume = AudioSafetyPolicy.sanitizeHearingVolume(
                preferences[Keys.HearingVolume] ?: DefaultVolume,
                volumeBooster,
                boosterLevel,
                extendedGain,
            ),
            balance = (preferences[Keys.Balance] ?: 0).coerceIn(-100, 100),
            volumeBooster = volumeBooster,
            leftVolume = (preferences[Keys.LeftVolume] ?: DefaultChannelVolume).coerceIn(0, 100),
            rightVolume = (preferences[Keys.RightVolume] ?: DefaultChannelVolume).coerceIn(0, 100),
            volumeBoosterLevel = boosterLevel,
            extendedGain = extendedGain,
        )
        upsertOutputProfile(preferences, profile)
    }

    private fun currentOutputProfile(
        preferences: Preferences,
        deviceKey: String,
    ): OutputDeviceProfile {
        return preferences[Keys.DevicePreferences]
            .orEmpty()
            .mapNotNull(OutputDeviceProfile::decode)
            .firstOrNull { it.deviceKey == deviceKey }
            ?: OutputDeviceProfile(
                deviceKey = deviceKey,
                volume = preferences[Keys.HearingVolume] ?: DefaultVolume,
                balance = preferences[Keys.Balance] ?: 0,
                volumeBooster = preferences[Keys.VolumeBooster] ?: false,
                leftVolume = preferences[Keys.LeftVolume] ?: DefaultChannelVolume,
                rightVolume = preferences[Keys.RightVolume] ?: DefaultChannelVolume,
                volumeBoosterLevel = preferences[Keys.VolumeBoosterLevel] ?: AudioSafetyPolicy.InitialBoosterLevel,
                extendedGain = preferences[Keys.ExtendedGain] ?: false,
            )
    }

    private fun sanitizeHearingVolume(volume: Int, preferences: Preferences): Int {
        val extendedGain = preferences[Keys.ExtendedGain] ?: false
        val boosterLevel = AudioSafetyPolicy.sanitizeBoosterLevel(
            preferences[Keys.VolumeBoosterLevel] ?: AudioSafetyPolicy.InitialBoosterLevel,
            extendedGain,
        )
        return AudioSafetyPolicy.sanitizeHearingVolume(
            volume,
            preferences[Keys.VolumeBooster] ?: false,
            boosterLevel,
            extendedGain,
        )
    }

    private fun upsertOutputProfile(
        preferences: MutablePreferences,
        profile: OutputDeviceProfile,
    ) {
        val updated = preferences[Keys.DevicePreferences]
            .orEmpty()
            .mapNotNull(OutputDeviceProfile::decode)
            .filterNot { it.deviceKey == profile.deviceKey }
            .mapTo(mutableSetOf(), OutputDeviceProfile::encode)
        updated += profile.encode()
        preferences[Keys.DevicePreferences] = updated
    }

    private fun writeImportedSettings(
        preferences: MutablePreferences,
        imported: AppSettings,
    ) {
        val safe = SettingsTransfer.applyImportSafety(imported)
        preferences[Keys.Theme] = safe.theme.name
        preferences[Keys.TextSize] = safe.textSize.name
        preferences[Keys.HighContrast] = safe.highContrast
        preferences[Keys.HearingVolume] = safe.hearingVolume
        preferences[Keys.HapticFeedback] = safe.hapticFeedback
        preferences[Keys.Balance] = safe.balance
        preferences[Keys.LeftVolume] = safe.leftVolume
        preferences[Keys.RightVolume] = safe.rightVolume
        preferences[Keys.AdvancedMode] = safe.advancedMode
        preferences[Keys.Language] = safe.language.name
        preferences[Keys.AutomaticSpeechEnhancement] = safe.automaticSpeechEnhancement
        preferences[Keys.NoiseReductionMode] = safe.noiseReductionMode.name
        preferences[Keys.NoiseSuppressionLevel] = safe.noiseSuppressionLevel
        preferences[Keys.DistantVoiceBoost] = safe.distantVoiceBoost
        preferences[Keys.NoiseGateThreshold] = safe.noiseGateThreshold
        preferences[Keys.SpeechClarityBoost] = safe.speechClarityBoost
        preferences[Keys.AutomaticSpeechEq] = safe.automaticSpeechEq
        preferences[Keys.ManualEqBass] = safe.manualEqBass
        preferences[Keys.ManualEqVoiceClarity] = safe.manualEqVoiceClarity
        preferences[Keys.ManualEqTreble] = safe.manualEqTreble
        preferences[Keys.VolumeBooster] = safe.volumeBooster
        preferences[Keys.VolumeBoosterLevel] = safe.volumeBoosterLevel
        preferences[Keys.ExtendedGain] = safe.extendedGain
        preferences[Keys.StartWhenDeviceConnects] = safe.startWhenDeviceConnects
    }

    private object Keys {
        val Theme = stringPreferencesKey("theme")
        val TextSize = stringPreferencesKey("text_size")
        val HighContrast = booleanPreferencesKey("high_contrast")
        val HearingVolume = intPreferencesKey("hearing_volume")
        val HapticFeedback = booleanPreferencesKey("haptic_feedback")
        val Balance = intPreferencesKey("balance")
        val LeftVolume = intPreferencesKey("left_volume")
        val RightVolume = intPreferencesKey("right_volume")
        val PreferredMicrophoneDeviceKey = stringPreferencesKey("preferred_microphone_device_key")
        val PreferredOutputDeviceKey = stringPreferencesKey("preferred_output_device_key")
        val AdvancedMode = booleanPreferencesKey("advanced_mode")
        val Language = stringPreferencesKey("language")
        val DevicePreferences = stringSetPreferencesKey("device_preferences")
        val WarningAcknowledgements = stringSetPreferencesKey("warning_acknowledgements")
        val AutomaticSpeechEnhancement = booleanPreferencesKey("automatic_speech_enhancement")
        val NoiseReductionMode = stringPreferencesKey("noise_reduction_mode")
        val NoiseSuppressionLevel = intPreferencesKey("noise_suppression_level")
        val DistantVoiceBoost = intPreferencesKey("distant_voice_boost")
        val NoiseGateThreshold = intPreferencesKey("noise_gate_threshold")
        val SpeechClarityBoost = intPreferencesKey("speech_clarity_boost")
        val AutomaticSpeechEq = booleanPreferencesKey("automatic_speech_eq")
        val ManualEqBass = intPreferencesKey("manual_eq_bass")
        val ManualEqVoiceClarity = intPreferencesKey("manual_eq_voice_clarity")
        val ManualEqTreble = intPreferencesKey("manual_eq_treble")
        val VolumeBooster = booleanPreferencesKey("volume_booster")
        val VolumeBoosterLevel = intPreferencesKey("volume_booster_level")
        val ExtendedGain = booleanPreferencesKey("extended_gain")
        val StartWhenDeviceConnects = booleanPreferencesKey("start_when_device_connects")
    }

    private companion object {
        const val AutomaticOutputProfileKey = "automatic"
        const val DefaultVolume = 75
        const val DefaultChannelVolume = 100
        const val PhoneSpeakerDefaultVolume = 50
    }
}
