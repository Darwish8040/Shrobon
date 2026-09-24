package com.shrobon.audio

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test

class GtcrnModelAssetTest {
    @Test fun bundledStreamingModelMatchesEvaluatedArtifact() {
        val name = "gtcrn_502ebfab.onnx"
        val model = sequenceOf(File("src/main/assets/$name"), File("app/src/main/assets/$name"))
            .first(File::isFile)
        val bytes = model.readBytes()
        assertEquals(535_190, bytes.size)
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals("b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87", hash)
    }
}
