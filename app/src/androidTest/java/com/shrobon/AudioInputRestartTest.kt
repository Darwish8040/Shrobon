package com.shrobon

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shrobon.audio.DspConfiguration
import com.shrobon.audio.NativeAudioEngine
import com.shrobon.data.SpeechEnhancementModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioInputRestartTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reopenedInputsDeliverFramesWithNormalAndCompatibilityStreams() {
        val context = compose.activity
        assumeTrue(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val microphones = manager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            .map { it.id }.take(2)
        assumeTrue(microphones.isNotEmpty())
        val inputs = listOf(0) + microphones
        val errors = java.util.concurrent.CopyOnWriteArrayList<NativeAudioEngine.NativeError>()
        val engine = NativeAudioEngine(object : NativeAudioEngine.Listener {
            override fun onNativeAudioError(error: NativeAudioEngine.NativeError, generation: Long) { errors += error }
        }, context.assets)
        val config = DspConfiguration.fromControls(
            hearingVolume = 0, speechEqualizerEnabled = false,
            volumeBoosterEnabled = false, volumeBoosterLevel = 1,
            extendedGainEnabled = false, leftVolume = 100, rightVolume = 100, balance = 0,
            speechEnhancementModel = SpeechEnhancementModel.Gtcrn,
        ).copy(outputMutedForSafety = true)
        try {
            for (compatibility in listOf(false, true, true)) {
                for (input in inputs) {
                    val result = engine.start(
                        configuration = config,
                        defaultSampleRate = 48000, defaultFramesPerBurst = 0,
                        inputDeviceId = input, outputDeviceId = 0,
                        forceCompatibilityMode = compatibility,
                    )
                    assertTrue("Input $input start: $result", result == NativeAudioEngine.StartResult.Active || result == NativeAudioEngine.StartResult.RouteFallback)
                    val deadline = SystemClock.elapsedRealtime() + 5000
                    while (engine.inputFramesRead() == 0L && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(25)
                    val first = engine.inputFramesRead()
                    assertTrue("Input $input produced no frames", first > 0L)
                    SystemClock.sleep(150)
                    assertTrue("Input $input stopped advancing", engine.inputFramesRead() > first)
                    assertEquals(12, engine.diagnostics().size)
                    engine.stop()
                    assertEquals(0L, engine.inputFramesRead())
                }
            }
            assertTrue("Unexpected native stream errors: $errors", errors.isEmpty())
        } finally {
            engine.close()
        }
    }
}
