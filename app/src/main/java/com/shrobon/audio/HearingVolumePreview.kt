package com.shrobon.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.Closeable
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HearingVolumePreview(context: Context) : Closeable {
    private val applicationContext = context.applicationContext
    private val audioManager = applicationContext.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mutableReady = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = mutableReady.asStateFlow()

    private var textToSpeech: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var pendingFile: File? = null
    private var pendingUtteranceId: String? = null
    private var pendingOutputDeviceId = 0
    private var pendingVolume = 0f

    init {
        textToSpeech = TextToSpeech(applicationContext) { status ->
            mainHandler.post { configureTextToSpeech(status) }
        }
    }

    fun play(
        sentence: String,
        languageTag: String?,
        outputDeviceId: Int,
        volume: Float,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val engine = textToSpeech ?: return false
        if (!mutableReady.value || sentence.isBlank()) return false
        val output = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == outputDeviceId && AudioOutputSafety.isHeadphoneOutput(it) }
            ?: return false
        val locale = languageTag?.let(Locale::forLanguageTag) ?: Locale.getDefault()
        val voice = engine.voices
            .orEmpty()
            .filterNot { it.isNetworkConnectionRequired }
            .firstOrNull { it.locale.language == locale.language }
            ?: return false
        if (engine.voice != voice && engine.setVoice(voice) == TextToSpeech.ERROR) return false

        stopPlayback()
        val file = File.createTempFile("shrobon_preview_", ".wav", applicationContext.cacheDir)
        val utteranceId = UUID.randomUUID().toString()
        pendingFile = file
        pendingUtteranceId = utteranceId
        pendingOutputDeviceId = output.id
        pendingVolume = volume.takeIf(Float::isFinite)?.coerceIn(0f, 0.4f) ?: 0f
        val result = engine.synthesizeToFile(sentence, Bundle(), file, utteranceId)
        if (result == TextToSpeech.SUCCESS) return true
        clearPendingFile()
        return false
    }

    fun stopPreview() {
        textToSpeech?.stop()
        stopPlayback()
    }

    override fun close() {
        mutableReady.value = false
        stopPreview()
        textToSpeech?.shutdown()
        textToSpeech = null
    }

    private fun configureTextToSpeech(status: Int) {
        val engine = textToSpeech
        if (status != TextToSpeech.SUCCESS || engine == null) {
            mutableReady.value = false
            return
        }
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        engine.setSpeechRate(0.9f)
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == pendingUtteranceId) {
                        mainHandler.post { playPendingFile() }
                    }
                }

                @Deprecated("Deprecated by Android")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == pendingUtteranceId) {
                        mainHandler.post(::clearPendingFile)
                    }
                }
            },
        )
        mutableReady.value = engine.voices.orEmpty().any { !it.isNetworkConnectionRequired }
    }

    private fun playPendingFile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            clearPendingFile()
            return
        }
        val file = pendingFile ?: return
        val output = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull {
                it.id == pendingOutputDeviceId && AudioOutputSafety.isHeadphoneOutput(it)
            }
            ?: run {
                clearPendingFile()
                return
            }
        val player = MediaPlayer()
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            check(player.setPreferredDevice(output))
            player.setDataSource(file.absolutePath)
            player.setVolume(pendingVolume, pendingVolume)
            player.setOnCompletionListener { stopPlayback() }
            player.setOnErrorListener { _, _, _ ->
                stopPlayback()
                true
            }
            player.prepare()
            mediaPlayer = player
            player.start()
        }.onFailure {
            player.release()
            clearPendingFile()
        }
    }

    private fun stopPlayback() {
        mediaPlayer?.runCatching { stop() }
        mediaPlayer?.release()
        mediaPlayer = null
        clearPendingFile()
    }

    private fun clearPendingFile() {
        pendingFile?.delete()
        pendingFile = null
        pendingUtteranceId = null
        pendingOutputDeviceId = 0
        pendingVolume = 0f
    }
}
