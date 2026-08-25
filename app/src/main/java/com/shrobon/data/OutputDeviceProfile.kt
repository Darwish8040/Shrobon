package com.shrobon.data

data class OutputDeviceProfile(
    val deviceKey: String,
    val volume: Int,
    val balance: Int,
    val volumeBooster: Boolean,
    val leftVolume: Int = 100,
    val rightVolume: Int = 100,
    val volumeBoosterLevel: Int = 1,
    val extendedGain: Boolean = false,
) {
    fun encode(): String = listOf(
        CurrentVersion,
        volume.coerceIn(0, 200).toString(),
        balance.coerceIn(-100, 100).toString(),
        if (volumeBooster) "1" else "0",
        leftVolume.coerceIn(0, 100).toString(),
        rightVolume.coerceIn(0, 100).toString(),
        volumeBoosterLevel.coerceIn(1, 5).toString(),
        if (extendedGain) "1" else "0",
        deviceKey,
    ).joinToString(Separator)

    companion object {
        private const val CurrentVersion = "v4"
        private const val Separator = "|"

        fun decode(value: String): OutputDeviceProfile? {
            return when {
                value.startsWith("v4$Separator") -> decodeV4(value)
                value.startsWith("v3$Separator") -> decodeV3(value)
                value.startsWith("v2$Separator") -> decodeV2(value)
                value.startsWith("v1$Separator") -> decodeV1(value)
                else -> null
            }
        }

        private fun decodeV4(value: String): OutputDeviceProfile? {
            val parts = value.split(Separator, limit = 9)
            if (parts.size != 9 || parts[8].isBlank()) return null
            return OutputDeviceProfile(
                deviceKey = parts[8],
                volume = parts[1].hearingVolumeOrNull() ?: return null,
                balance = parts[2].toIntOrNull()?.takeIf { it in -100..100 } ?: return null,
                volumeBooster = parts[3].booleanOrNull() ?: return null,
                leftVolume = parts[4].percentageOrNull() ?: return null,
                rightVolume = parts[5].percentageOrNull() ?: return null,
                volumeBoosterLevel = parts[6].toIntOrNull()?.takeIf { it in 1..5 }
                    ?: return null,
                extendedGain = parts[7].booleanOrNull() ?: return null,
            )
        }

        private fun decodeV3(value: String): OutputDeviceProfile? {
            val parts = value.split(Separator, limit = 9)
            if (parts.size != 9 || parts[8].isBlank()) return null
            return OutputDeviceProfile(
                deviceKey = parts[8],
                volume = parts[1].percentageOrNull() ?: return null,
                balance = parts[2].toIntOrNull()?.takeIf { it in -100..100 } ?: return null,
                volumeBooster = parts[3].booleanOrNull() ?: return null,
                leftVolume = parts[4].percentageOrNull() ?: return null,
                rightVolume = parts[5].percentageOrNull() ?: return null,
                volumeBoosterLevel = parts[6].toIntOrNull()?.takeIf { it in 1..5 }
                    ?: return null,
                extendedGain = parts[7].booleanOrNull() ?: return null,
            )
        }

        private fun decodeV2(value: String): OutputDeviceProfile? {
            val parts = value.split(Separator, limit = 7)
            if (parts.size != 7 || parts[6].isBlank()) return null
            return OutputDeviceProfile(
                deviceKey = parts[6],
                volume = parts[1].percentageOrNull() ?: return null,
                balance = parts[2].toIntOrNull()?.takeIf { it in -100..100 } ?: return null,
                volumeBooster = parts[3].booleanOrNull() ?: return null,
                leftVolume = parts[4].percentageOrNull() ?: return null,
                rightVolume = parts[5].percentageOrNull() ?: return null,
            )
        }

        private fun decodeV1(value: String): OutputDeviceProfile? {
            val parts = value.split(Separator, limit = 5)
            if (parts.size != 5 || parts[4].isBlank()) return null
            return OutputDeviceProfile(
                deviceKey = parts[4],
                volume = parts[1].percentageOrNull() ?: return null,
                balance = parts[2].toIntOrNull()?.takeIf { it in -100..100 } ?: return null,
                volumeBooster = parts[3].booleanOrNull() ?: return null,
            )
        }

        private fun String.percentageOrNull(): Int? =
            toIntOrNull()?.takeIf { it in 0..100 }

        private fun String.hearingVolumeOrNull(): Int? =
            toIntOrNull()?.takeIf { it in 0..200 }

        private fun String.booleanOrNull(): Boolean? = when (this) {
            "1" -> true
            "0" -> false
            else -> null
        }
    }
}
