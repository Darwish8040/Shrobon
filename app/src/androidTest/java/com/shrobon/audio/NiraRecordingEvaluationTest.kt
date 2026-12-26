package com.shrobon.audio

import android.content.res.AssetManager
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class NiraRecordingEvaluationTest {
    @Test
    fun evaluateSuppliedRecording() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("niraFixture") == "true")
        assumeTrue(NativeAudioEngine.isNiraSupported())
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "nira-evaluation")
        val bytes = File(directory, "input.f32").readBytes()
        assertTrue(bytes.isNotEmpty() && bytes.size % 4 == 0 && bytes.size <= 48000 * 180 * 4)
        val input = FloatArray(bytes.size / 4)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(input)
        assertTrue(input.all(Float::isFinite))
        for (strength in listOf(0, 85, 100)) {
            val started = System.nanoTime()
            val output = processFixture(instrumentation.targetContext.assets, input, strength.toFloat())
            assertNotNull(output)
            assertTrue(output!!.all(Float::isFinite) && output.any { it != 0f })
            val result = ByteBuffer.allocate(output.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            result.asFloatBuffer().put(output)
            File(directory, "nira-$strength.f32").writeBytes(result.array())
            Log.i("NiraRecordingEvaluation", "strength=$strength samples=${output.size} elapsedMs=${(System.nanoTime() - started) / 1000000}")
        }
    }

    private external fun processFixture(assets: AssetManager, input: FloatArray, strength: Float): FloatArray?
}
