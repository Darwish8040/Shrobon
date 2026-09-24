package com.shrobon.ui

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.shrobon.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberSkyStills(): Pair<ImageBitmap, ImageBitmap>? {
    val resources = LocalContext.current.applicationContext.resources
    val images by produceState<Pair<ImageBitmap, ImageBitmap>?>(null, resources) {
        value = withContext(Dispatchers.IO) {
            fun decode(id: Int): ImageBitmap {
                val bitmap = android.graphics.BitmapFactory.decodeResource(resources, id,
                    android.graphics.BitmapFactory.Options().apply { inScaled = false })
                bitmap.prepareToDraw()
                return bitmap.asImageBitmap()
            }
            decode(R.drawable.bg_day) to decode(R.drawable.bg_night)
        }
    }
    return images
}

internal object SkyFrames {
    private val dusk = floatArrayOf(
        0f, 0f, .009f, .021f, .039f, .061f, .088f, .121f, .157f, .198f,
        .24f, .287f, .336f, .385f, .437f, .489f, .541f, .594f, .645f, .694f,
        .743f, .788f, .83f, .867f, .901f, .931f, .956f, .975f, .988f, .997f, 1f,
    )
    private val caps = longArrayOf(
        0xFEE0D1, 0xFEE0D1, 0xFEDED0, 0xFDDACE, 0xFDD5CB, 0xFBD0C8,
        0xF9CAC6, 0xF3C3C1, 0xEBBABC, 0xE1B0B7, 0xD6A6B1, 0xCA9AAC,
        0xBC8EA6, 0xAE839E, 0xA07898, 0x916E91, 0x83638A, 0x765A82,
        0x69507A, 0x5B476F, 0x4E3E66, 0x42365D, 0x372F54, 0x2D284A,
        0x252243, 0x1E1E3C, 0x171A36, 0x131632, 0x0F142E, 0x0B122B, 0x0B112B,
    )

    fun index(positionMs: Int, toDark: Boolean): Int {
        val frame = (positionMs.coerceAtLeast(0) / (1000f / 30)).toInt().coerceIn(0, 30)
        return if (toDark) frame else 30 - frame
    }

    fun dusk(frame: Int) = dusk[frame.coerceIn(0, 30)]
    fun cap(frame: Int) = 0xFF000000 or caps[frame.coerceIn(0, 30)]
}

// The TextureView owns the video frame until the replacement still has drawn.
@Composable
internal fun SkyTransitionVideo(
    target: Boolean?,
    prepareToDark: Boolean,
    preparationKey: Int,
    modifier: Modifier,
    onFirstFrame: () -> Unit,
    onFrame: (Int) -> Unit,
    onComplete: () -> Unit,
    onFailure: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val firstFrame by rememberUpdatedState(onFirstFrame)
    val frameCallback by rememberUpdatedState(onFrame)
    val completeCallback by rememberUpdatedState(onComplete)
    val failureCallback by rememberUpdatedState(onFailure)
    val view = remember { TextureView(context).apply { isOpaque = false } }
    var surfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
    var rendered by remember { mutableStateOf(false) }
    var playbackStarted by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<SkyVideoPlayer?>(null) }
    val currentTarget by rememberUpdatedState(target)
    val direction = target ?: prepareToDark

    DisposableEffect(view) {
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                surfaceTexture = texture
            }
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                surfaceTexture = null
                return true
            }
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
                if (currentTarget != null && playbackStarted && !rendered) {
                    rendered = true
                    firstFrame()
                }
            }
        }
        if (view.isAvailable) surfaceTexture = view.surfaceTexture
        onDispose { view.surfaceTextureListener = null }
    }
    AndroidView(factory = { view }, modifier = modifier)

    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        delay(1500)
        if (!rendered) failureCallback()
    }
    DisposableEffect(surfaceTexture) {
        val controller = surfaceTexture?.let { texture ->
            SkyVideoPlayer(
                context, texture,
                onStarted = { playbackStarted = true },
                onFrame = { frame -> if (currentTarget != null) frameCallback(frame) },
                onComplete = { if (currentTarget != null) completeCallback() },
                onFailure = { if (currentTarget != null) failureCallback() },
            )
        }
        player = controller
        onDispose {
            controller?.close()
            player = null
        }
    }
    LaunchedEffect(player, direction, preparationKey) {
        playbackStarted = false
        rendered = false
        player?.prepare(direction)
        if (target != null) player?.play()
    }
    LaunchedEffect(target) {
        if (target != null) {
            rendered = false
            player?.play()
        }
    }
}
