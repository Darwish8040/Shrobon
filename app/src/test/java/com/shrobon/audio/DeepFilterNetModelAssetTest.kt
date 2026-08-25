package com.shrobon.audio

import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepFilterNetModelAssetTest {
    @Test
    fun bundledModelHasExpectedHashAndOnnxComponents() {
        val model = sequenceOf(
            File("src/main/assets/$ModelName"),
            File("app/src/main/assets/$ModelName"),
        ).first(File::isFile)
        val bytes = model.readBytes()

        assertEquals(ExpectedBytes, bytes.size)
        assertEquals(ExpectedSha256, bytes.sha256())
        assertTrue(bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())

        val tar = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        val entries = tarEntries(tar)
        assertEquals(1_954_042L, entries["tmp/export/enc.onnx"])
        assertEquals(3_292_397L, entries["tmp/export/erb_dec.onnx"])
        assertEquals(3_340_803L, entries["tmp/export/df_dec.onnx"])
        assertEquals(2_067L, entries["tmp/export/config.ini"])
    }

    private fun tarEntries(tar: ByteArray): Map<String, Long> {
        val entries = mutableMapOf<String, Long>()
        var offset = 0
        while (offset + TarBlockBytes <= tar.size) {
            val header = tar.copyOfRange(offset, offset + TarBlockBytes)
            if (header.all { it == 0.toByte() }) break
            val name = header.copyOfRange(0, 100)
                .takeWhile { it != 0.toByte() }
                .toByteArray()
                .decodeToString()
            val size = header.copyOfRange(124, 136)
                .takeWhile { it != 0.toByte() }
                .toByteArray()
                .decodeToString()
                .trim()
                .toLong(radix = 8)
            entries[name] = size
            offset += TarBlockBytes +
                (((size + TarBlockBytes - 1) / TarBlockBytes) * TarBlockBytes).toInt()
        }
        return entries
    }

    private fun ByteArray.sha256(): String = MessageDigest.getInstance("SHA-256")
        .digest(this)
        .joinToString("") { "%02x".format(it) }

    private companion object {
        const val ModelName = "deepfilternet3_onnx_d375b2d8.dfmodel"
        const val ExpectedBytes = 7_983_136
        const val TarBlockBytes = 512
        const val ExpectedSha256 =
            "c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616"
    }
}
