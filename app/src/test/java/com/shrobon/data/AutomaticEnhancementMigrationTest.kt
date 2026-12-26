package com.shrobon.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomaticEnhancementMigrationTest {
    @Test fun upgradeRetiresGatePreservesSwitchVolumeAndEarsAndRunsOnce() {
        val gate = intPreferencesKey("noise_gate_threshold")
        val clarity = intPreferencesKey("speech_clarity_boost")
        val volume = intPreferencesKey("hearing_volume")
        val left = intPreferencesKey("left_volume")
        val enabled = booleanPreferencesKey("automatic_speech_enhancement")
        val old = preferencesOf(gate to 50, clarity to 80, volume to 63, left to 42, enabled to false)
        val migrated = AutomaticEnhancementMigration.apply(old)
        assertNull(migrated[gate])
        assertEquals(20, migrated[clarity])
        assertEquals(63, migrated[volume])
        assertEquals(42, migrated[left])
        assertEquals(false, migrated[enabled])
        assertEquals(migrated, AutomaticEnhancementMigration.apply(migrated))
    }
    @Test fun freshAndResetDefaultsRemainAutomatic() {
        val migrated = AutomaticEnhancementMigration.apply(preferencesOf())
        assertEquals(15, migrated[intPreferencesKey("speech_clarity_boost")])
        assertEquals(90, migrated[intPreferencesKey("noise_suppression_level")])
        assertEquals(true, AppSettings().automaticSpeechEnhancement)
    }
}
