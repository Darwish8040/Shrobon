package com.shrobon.data

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferencesSerializer
import okio.FileSystem
import okio.Path.Companion.toPath
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeechTuningSettingsTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test fun defaultModelUsesSupportAndPreservesAnExplicitChoice() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = testStore(scope) { File(temporaryFolder.root, "model-default.preferences_pb") }
            val supported = SettingsRepository(store, niraSupported = true)
            val unsupported = SettingsRepository(store, niraSupported = false)
            assertEquals(SpeechEnhancementModel.Nira, supported.settings.first().speechEnhancementModel)
            assertEquals(SpeechEnhancementModel.Gtcrn, unsupported.settings.first().speechEnhancementModel)
            supported.setSpeechEnhancementModel(SpeechEnhancementModel.Gtcrn)
            assertEquals(SpeechEnhancementModel.Gtcrn, supported.settings.first().speechEnhancementModel)
            supported.setSpeechEnhancementModel(SpeechEnhancementModel.Nira)
            assertEquals(SpeechEnhancementModel.Gtcrn, unsupported.settings.first().speechEnhancementModel)
            assertEquals(SpeechEnhancementModel.Nira, supported.settings.first().speechEnhancementModel)
            supported.resetAll()
            assertEquals(SpeechEnhancementModel.Nira, supported.settings.first().speechEnhancementModel)
        } finally {
            scope.cancel()
        }
    }

    private fun testStore(scope: CoroutineScope, produceFile: () -> File) =
        PreferenceDataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PreferencesSerializer,
                producePath = { produceFile().absolutePath.toPath() },
            ),
            scope = scope,
        )

    @Test fun savesAndRestoresTuningAcrossReopeningTheStore() = runBlocking {
        val file = File(temporaryFolder.root, "tuning.preferences_pb")
        val job = SupervisorJob()
        val store = testStore(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        val repository = SettingsRepository(store)
        assertEquals(AppSettings(), repository.settings.first())
        for (control in SpeechTuningControl.entries) repository.setSpeechTuning(control, control.range.last)
        repository.setAutomaticSpeechEnhancement(false)
        repository.setSpeechEnhancementModel(SpeechEnhancementModel.Nira)
        job.cancel()
        job.join()
        val reopenedScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val reopened = SettingsRepository(testStore(scope = reopenedScope) { file })
            val saved = reopened.settings.first()
            for (control in SpeechTuningControl.entries) assertEquals(control.range.last, control.value(saved))
            assertFalse(saved.automaticSpeechEnhancement)
            assertEquals(SpeechEnhancementModel.Nira, saved.speechEnhancementModel)
        } finally {
            reopenedScope.cancel()
        }
    }

    @Test fun modelsKeepIndependentVolumesAcrossReopeningAndDefaultsUseNinetyPercent() = runBlocking {
        val file = File(temporaryFolder.root, "model-volumes.preferences_pb")
        val job = SupervisorJob()
        val repository = SettingsRepository(testStore(CoroutineScope(Dispatchers.IO + job)) { file })
        try {
            assertEquals(90, repository.settings.first().noiseSuppressionLevel)
            assertEquals(300, repository.settings.first().playbackVolume)
            repository.setHearingVolume(150)
            assertEquals(150, repository.settings.first().playbackVolume)
            assertEquals(75, repository.settings.first().hearingVolume)
            repository.setSpeechEnhancementModel(SpeechEnhancementModel.Gtcrn)
            repository.setHearingVolume(60)
            assertEquals(60, repository.settings.first().playbackVolume)
            repository.setSpeechEnhancementModel(SpeechEnhancementModel.Nira)
            assertEquals(150, repository.settings.first().playbackVolume)
            repository.setHearingVolume(-1)
            assertEquals(0, repository.settings.first().playbackVolume)
            repository.setHearingVolume(999)
            assertEquals(300, repository.settings.first().playbackVolume)
            repository.setHearingVolume(150)
            repository.setNoiseSuppressionLevel(85)
        } finally {
            job.cancel()
            job.join()
        }
        val reopenedScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val reopened = SettingsRepository(testStore(reopenedScope) { file })
            val saved = reopened.settings.first()
            assertEquals(150, saved.playbackVolume)
            assertEquals(60, saved.hearingVolume)
            assertEquals(85, saved.noiseSuppressionLevel)
            reopened.resetSpeechTuning()
            assertEquals(90, reopened.settings.first().noiseSuppressionLevel)
            assertEquals(150, reopened.settings.first().playbackVolume)
            reopened.resetAll()
            assertEquals(AppSettings(), reopened.settings.first())
        } finally {
            reopenedScope.cancel()
        }
    }

    @Test fun missingKeysPreserveExistingChoicesAndResetOnlyThisSection() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = testStore(scope = scope) {
                File(temporaryFolder.root, "reset.preferences_pb")
            }
            store.edit {
                it[intPreferencesKey("noise_suppression_level")] = 55
                it[intPreferencesKey("distant_voice_boost")] = 230
                it[intPreferencesKey("speech_clarity_boost")] = 17
            }
            val repository = SettingsRepository(store)
            val old = repository.settings.first()
            assertEquals(55, old.noiseSuppressionLevel)
            assertEquals(35, old.presenceGainDb)
            assertEquals(2400, old.presenceFrequencyHz)
            assertEquals(0, old.lowMidCutDb)
            assertEquals(350, old.lowMidFrequencyHz)
            assertEquals(0, old.outputGainDb)
            repository.setAutomaticSpeechEnhancement(false)
            repository.setLeftVolume(40)
            repository.setSpeechTuning(SpeechTuningControl.OutputGain, 60)
            repository.setSpeechTuning(SpeechTuningControl.PresenceGain, 60)
            val beforeReset = repository.settings.first()
            repository.resetSpeechTuning()
            val reset = repository.settings.first()
            assertEquals(beforeReset.copy(noiseSuppressionLevel = 90, presenceGainDb = 35, outputGainDb = 0), reset)
        } finally {
            scope.cancel()
        }
    }

    @Test fun invalidSavedAndRequestedValuesAreClamped() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = testStore(scope = scope) {
                File(temporaryFolder.root, "bounds.preferences_pb")
            }
            val repository = SettingsRepository(store)
            store.edit { preferences ->
                SpeechTuningControl.entries.forEach { preferences[it.key] = Int.MIN_VALUE }
                preferences[stringPreferencesKey("speech_enhancement_model")] = "UnknownFutureModel"
            }
            val loaded = repository.settings.first()
            assertEquals(SpeechEnhancementModel.Nira, loaded.speechEnhancementModel)
            for (control in SpeechTuningControl.entries) assertEquals(control.range.first, control.value(loaded))
            for (control in SpeechTuningControl.entries) repository.setSpeechTuning(control, Int.MAX_VALUE)
            val saved = repository.settings.first()
            for (control in SpeechTuningControl.entries) assertEquals(control.range.last, control.value(saved))
        } finally {
            scope.cancel()
        }
    }
}
