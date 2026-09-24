package com.shrobon.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import com.shrobon.R
import java.util.concurrent.atomic.AtomicInteger

// All MediaPlayer calls and listeners share one looper; UI callbacks carry a generation.
internal class SkyVideoPlayer(
    private val context: Context,
    private val texture: SurfaceTexture,
    private val onStarted: () -> Unit,
    private val onFrame: (Int) -> Unit,
    private val onComplete: () -> Unit,
    private val onFailure: () -> Unit,
) : AutoCloseable {
    private val thread = HandlerThread("ShrobonSkyPlayback").apply { start() }
    private val worker = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger()
    private var closed = false
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var requested = false
    private var playing = false
    private var toDark = false
    private var lastFrame = 0
    private var startedAt = 0L

    fun prepare(dark: Boolean) {
        if (closed) return
        val token = generation.incrementAndGet()
        worker.post {
            releasePlayer()
            if (token != generation.get()) return@post
            toDark = dark
            lastFrame = if (dark) 0 else 30
            try {
                val video = MediaPlayer().also { player = it }
                surface = Surface(texture).also(video::setSurface)
                video.setVolume(0f, 0f)
                context.resources.openRawResourceFd(if (dark) R.raw.sky_to_night else R.raw.sky_to_day).use {
                    video.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
                video.setOnPreparedListener {
                    if (token == generation.get()) {
                        prepared = true
                        if (requested) start(token)
                    }
                }
                video.setOnCompletionListener {
                    if (token == generation.get() && playing) {
                        playing = false
                        publish(token) {
                            onFrame(if (dark) 30 else 0)
                            onComplete()
                        }
                    }
                }
                video.setOnErrorListener { _, _, _ -> fail(token); true }
                video.prepareAsync()
                worker.postDelayed({
                    if (token == generation.get() && !prepared) fail(token)
                }, 1500)
            } catch (_: Exception) {
                fail(token)
            }
        }
    }

    fun play() {
        if (closed) return
        val token = generation.get()
        worker.post {
            if (token != generation.get()) return@post
            requested = true
            if (prepared) start(token)
        }
    }

    private fun start(token: Int) {
        if (playing) return
        try {
            player?.start() ?: return fail(token)
            playing = true
            startedAt = SystemClock.uptimeMillis()
            publish(token, onStarted)
            tick(token)
        } catch (_: Exception) {
            fail(token)
        }
    }

    private fun tick(token: Int) {
        if (token != generation.get() || !playing) return
        try {
            val frame = SkyFrames.index(player?.currentPosition ?: return fail(token), toDark)
            val next = if (toDark) maxOf(lastFrame, frame) else minOf(lastFrame, frame)
            if (next != lastFrame) {
                lastFrame = next
                publish(token) { onFrame(next) }
            }
            if (SystemClock.uptimeMillis() - startedAt > 2500) fail(token)
            else worker.postDelayed({ tick(token) }, 16)
        } catch (_: Exception) {
            fail(token)
        }
    }

    private fun publish(token: Int, callback: () -> Unit) {
        main.post { if (token == generation.get()) callback() }
    }

    private fun fail(token: Int) {
        if (token != generation.get()) return
        releasePlayer()
        publish(token, onFailure)
    }

    private fun releasePlayer() {
        playing = false
        prepared = false
        requested = false
        player?.apply {
            setOnPreparedListener(null)
            setOnCompletionListener(null)
            setOnErrorListener(null)
            release()
        }
        player = null
        surface?.release()
        surface = null
    }

    override fun close() {
        if (closed) return
        closed = true
        generation.incrementAndGet()
        worker.post {
            releasePlayer()
            worker.removeCallbacksAndMessages(null)
            thread.quitSafely()
        }
    }
}
