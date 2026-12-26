package com.shrobon.audio

import android.content.res.AssetManager
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class NiraModelTest {
    @Test
    fun suppressesSteadySyntheticNoise() {
        assumeTrue(NativeAudioEngine.isNiraSupported())
        val result = noiseProbe(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        Log.i("NiraNoiseProbe", result.joinToString())
        for (trial in 0..2) assertEquals(300f, result[trial * 2], 0f)
        assertTrue("Zero suppression must retain the test signal", result[1] > 0.5f)
        assertTrue("85% suppression must attenuate noise", result[3] < 0.2f && result[3] > 0f)
        assertTrue("Full suppression must attenuate noise: ${result.joinToString()}", result[5] < 0.01f && result[5] > 0f)
        assertTrue("Full suppression must be stronger than 85%", result[5] < result[3] * 0.1f)
    }

    @Test
    fun modelLoadsProcessesAndResetsWithoutMicrophone() {
        assumeTrue(NativeAudioEngine.isNiraSupported())
        repeat(2) {
            val result = probe(InstrumentationRegistry.getInstrumentation().targetContext.assets)
            assertEquals(80f, result[0], 0f)
            assertEquals(0f, result[1], 0f)
            assertTrue("Model must produce nonzero finite output", result[2].isFinite() && result[2] > 0f)
            assertTrue("Worker inference must run", result[3] > 0f)
            assertTrue("A stalled worker must expire queued audio", result[4] > 0f)
        }
    }

    private external fun probe(assets: AssetManager): FloatArray
    private external fun noiseProbe(assets: AssetManager): FloatArray
}
