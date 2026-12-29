package com.phoneuse.ui.background

import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.view.Surface
import android.view.View
import android.view.TextureView
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.phoneuse.app.BackgroundChoice
import com.phoneuse.app.BackgroundKind
import com.phoneuse.files.BackgroundStore
import com.phoneuse.files.ImageDownscaler
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * True while a photo/video background is chosen: the fades that dissolve content into the plain
 * page colour (chat top gradient, HomeLight, `scrollFade`) turn transparent so no band of plain
 * colour crosses the chosen media. Provided once at the root in MainActivity.
 */
val LocalCustomBackground = compositionLocalOf { false }

/**
 * The app background, first child of the root: the plain Quantum colour, with the chosen photo or
 * muted looping video cropped over it when there is one. Never interactive; any failure (file
 * gone, decode or playback error) leaves the plain colour.
 */
@Composable
fun AppBackground(choice: BackgroundChoice, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember(choice) {
        choice.fileName?.takeIf { choice.kind != BackgroundKind.NONE }
            ?.let { BackgroundStore(context).file(it) }
    }
    Box(modifier.fillMaxSize().background(pu.bg).clearAndSetSemantics { }) {
        if (file != null) {
            when (choice.kind) {
                BackgroundKind.PHOTO -> PhotoBackground(file)
                BackgroundKind.VIDEO -> key(file.path) { VideoBackground(file) }
                BackgroundKind.NONE -> Unit
            }
        }
    }
}

/** The photo decoded sampled to the view size, cropped to fill. */
@Composable
private fun PhotoBackground(file: File) {
    var viewSize by remember(file) { mutableStateOf(IntSize.Zero) }
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file, viewSize) {
        if (viewSize.width <= 0 || viewSize.height <= 0) return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    val sample = ImageDownscaler.sampleSize(
                        bounds.outWidth, bounds.outHeight, maxOf(viewSize.width, viewSize.height),
                    )
                    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                        ?.asImageBitmap()
                }
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { viewSize = it }) {
        image?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Playback state shared by the TextureView callbacks and the lifecycle observer. */
private class VideoPlayerState {
    var player: MediaPlayer? = null
    var surface: Surface? = null
    var prepared = false
    var wantPlay = false
    var videoWidth = 0
    var videoHeight = 0
    var rotation = 0

    fun startIfReady() {
        val p = player ?: return
        if (prepared && wantPlay) runCatching { if (!p.isPlaying) p.start() }
    }

    fun pause() {
        runCatching { if (player?.isPlaying == true) player?.pause() }
    }

    fun release() {
        player?.let { runCatching { it.release() } }
        player = null
        surface?.let { runCatching { it.release() } }
        surface = null
        prepared = false
    }
}

/**
 * The video muted and looping behind the content: framework [MediaPlayer] on a [TextureView],
 * cropped to fill by the view's transform matrix (rotation metadata applied there too), paused
 * with the activity and released with the surface. No audio focus is ever requested.
 */
@Composable
private fun VideoBackground(file: File) {
    var failed by remember(file) { mutableStateOf(false) }
    if (failed) return
    val state = remember(file) { VideoPlayerState() }
    val lifecycle = (LocalActivity.current as? LifecycleOwner)?.lifecycle
    DisposableEffect(state, lifecycle) {
        state.wantPlay = lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    state.wantPlay = true
                    state.startIfReady()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    state.wantPlay = false
                    state.pause()
                }
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            state.release()
        }
    }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.path)
                            state.rotation = retriever
                                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                                ?.toIntOrNull() ?: 0
                        } catch (e: Exception) {
                            state.rotation = 0
                        } finally {
                            runCatching { retriever.release() }
                        }
                        val player = MediaPlayer()
                        state.player = player
                        state.surface = Surface(surface)
                        player.setSurface(state.surface)
                        player.isLooping = true
                        player.setVolume(0f, 0f)
                        player.setOnVideoSizeChangedListener { _, w, h ->
                            state.videoWidth = w
                            state.videoHeight = h
                            applyCrop(this@apply, state)
                        }
                        player.setOnPreparedListener {
                            state.prepared = true
                            applyCrop(this@apply, state)
                            state.startIfReady()
                        }
                        player.setOnErrorListener { _, _, _ ->
                            state.release()
                            failed = true
                            true
                        }
                        try {
                            player.setDataSource(file.path)
                            player.prepareAsync()
                        } catch (e: Exception) {
                            state.release()
                            failed = true
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        applyCrop(this@apply, state)
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        state.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * Centre-crop: the TextureView stretches the frame to the view, so rotate it upright (when the
 * file carries rotation metadata) and scale it around the centre until it covers the view,
 * cropping the overflow. The aspect is restored by the anisotropic scale.
 */
private fun applyCrop(view: TextureView, state: VideoPlayerState) {
    val viewWidth = view.width
    val viewHeight = view.height
    val videoWidth = state.videoWidth
    val videoHeight = state.videoHeight
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
    val rotation = ((state.rotation % 360) + 360) % 360
    val turned = rotation == 90 || rotation == 270
    val aspect = if (turned) videoHeight.toFloat() / videoWidth else videoWidth.toFloat() / videoHeight
    val displayWidth = maxOf(viewWidth.toFloat(), viewHeight * aspect)
    val displayHeight = displayWidth / aspect
    // After the rotation the stretched frame occupies viewHeight × viewWidth (or the view itself).
    val contentWidth = if (turned) viewHeight.toFloat() else viewWidth.toFloat()
    val contentHeight = if (turned) viewWidth.toFloat() else viewHeight.toFloat()
    val matrix = Matrix()
    if (rotation != 0) matrix.postRotate(rotation.toFloat(), viewWidth / 2f, viewHeight / 2f)
    matrix.postScale(displayWidth / contentWidth, displayHeight / contentHeight, viewWidth / 2f, viewHeight / 2f)
    view.setTransform(matrix)
}
