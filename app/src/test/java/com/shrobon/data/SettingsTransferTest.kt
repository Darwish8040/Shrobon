package com.shrobon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTransferTest {
    @Test
    fun roundTripIncludesSupportedControlsButNotDeviceState() {
        val original = AppSettings(
            hearingVolume = 130,
            preferredMicrophoneDeviceKey = "private-microphone-route",
            preferredOutputDeviceKey = "private-output-route",
            advancedMode = true,
            devicePreferences = setOf("private-device-profile"),
            warningAcknowledgements = setOf("local-warning"),
            automaticSpeechEnhancement = true,
            noiseReductionMode = NoiseReductionMode.Manual,
            noiseSuppressionLevel = 65,
            automaticSpeechEq = false,
            manualEqBass = -3,
            manualEqVoiceClarity = 5,
            manualEqTreble = 2,
            volumeBooster = true,
            volumeBoosterLevel = 4,
            extendedGain = true,
        )

        val json = SettingsTransfer.encode(original)
        val restored = SettingsTransfer.decode(json)

        assertEquals(130, restored.hearingVolume)
        assertEquals(NoiseReductionMode.Manual, restored.noiseReductionMode)
        assertEquals(65, restored.noiseSuppressionLevel)
        assertFalse(restored.automaticSpeechEq)
        assertEquals(-3, restored.manualEqBass)
        assertEquals(5, restored.manualEqVoiceClarity)
        assertEquals(2, restored.manualEqTreble)
        assertEquals(VoiceFocusMode.Wide, restored.voiceFocus)
        assertTrue(restored.extendedGain)
        assertFalse(json.contains("private-microphone-route"))
        assertFalse(json.contains("private-output-route"))
        assertFalse(json.contains("private-device-profile"))
    }

    @Test
    fun importedValuesAreBounded() {
        val restored = SettingsTransfer.decode(
            """{
                "app":"Shrobon",
                "schemaVersion":1,
                "hearingVolume":999,
                "balance":400,
                "manualEqBass":-30,
                "manualEqVoiceClarity":40,
                "manualEqTreble":50,
                "extendedGain":false,
                "volumeBooster":false
            }""".trimIndent(),
        )

        assertEquals(100, restored.hearingVolume)
        assertEquals(100, restored.balance)
        assertEquals(-6, restored.manualEqBass)
        assertEquals(6, restored.manualEqVoiceClarity)
        assertEquals(6, restored.manualEqTreble)
    }

    @Test
    fun rejectsForeignSettingsFiles() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingsTransfer.decode("""{"app":"Other","schemaVersion":1}""")
        }
    }

    @Test
    fun importRequiresExtendedGainToBeEnabledAgain() {
        val imported = SettingsTransfer.applyImportSafety(
            AppSettings(
                hearingVolume = 200,
                volumeBooster = true,
                volumeBoosterLevel = 5,
                extendedGain = true,
            ),
        )

        assertFalse(imported.extendedGain)
        assertEquals(3, imported.volumeBoosterLevel)
        assertEquals(150, imported.hearingVolume)
    }
}
