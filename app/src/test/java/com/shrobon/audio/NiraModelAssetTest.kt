package com.shrobon.audio

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test

class NiraModelAssetTest {
    @Test
    fun bundledQualityModelContainsVerifiedSourceGraphAndWeights() {
        val name = "nira_quality.onnx"
        val model = sequenceOf(File("src/main/assets/$name"), File("app/src/main/assets/$name"))
            .first(File::isFile)
        val bytes = model.readBytes()
        assertEquals(21_233_088, bytes.size)
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals("cc74415984355cb27cd7bc3a9684d65631a92a1842fbf15e0cdc99045c455812", hash)
    }
}
