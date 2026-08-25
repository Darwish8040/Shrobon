package com.shrobon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutputDeviceProfileTest {
    @Test
    fun profileRoundTripPreservesDeviceKeyAndSettings() {
        val profile = OutputDeviceProfile(
            deviceKey = "output:8:address:Bluetooth | Earbuds",
            volume = 175,
            balance = -20,
            volumeBooster = true,
            leftVolume = 90,
            rightVolume = 75,
            volumeBoosterLevel = 5,
            extendedGain = true,
        )

        assertEquals(profile, OutputDeviceProfile.decode(profile.encode()))
    }

    @Test
    fun invalidProfileIsIgnored() {
        assertNull(OutputDeviceProfile.decode("not-a-profile"))
        assertNull(OutputDeviceProfile.decode("v1|101|0|0|device"))
        assertNull(OutputDeviceProfile.decode("v2|80|0|0|101|90|device"))
        assertNull(OutputDeviceProfile.decode("v3|80|0|1|90|90|6|1|device"))
        assertNull(OutputDeviceProfile.decode("v4|201|0|1|90|90|5|1|device"))
    }

    @Test
    fun legacyProfileGetsNeutralChannelVolumes() {
        assertEquals(
            OutputDeviceProfile(
                deviceKey = "legacy-device",
                volume = 70,
                balance = 10,
                volumeBooster = false,
            ),
            OutputDeviceProfile.decode("v1|70|10|0|legacy-device"),
        )
    }

    @Test
    fun phaseSixProfileGetsSafePhaseSevenDefaults() {
        assertEquals(
            OutputDeviceProfile(
                deviceKey = "phase-six-device",
                volume = 82,
                balance = -10,
                volumeBooster = true,
                leftVolume = 95,
                rightVolume = 85,
            ),
            OutputDeviceProfile.decode("v2|82|-10|1|95|85|phase-six-device"),
        )
    }
}
