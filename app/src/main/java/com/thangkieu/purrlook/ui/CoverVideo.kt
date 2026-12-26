package com.thangkieu.purrlook.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.frame
import com.thangkieu.purrlook.data.CoverFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

private const val TAG = "CoverVideo"

/**
 * Videos for the cover, made the way Purrdo makes them. Each one has a still picture saved where a photo would be,
 * so everything that works with photos (placing, the small tiles) works with it too, and the still shows whenever
 * it can't play.
 * The copy kept is small, short and silent, which makes it light to play over and over.
 */
@androidx.annotation.OptIn(UnstableApi::class)
object CoverVideo {
    const val MAX_SECONDS = 30
    private const val SHORT_SIDE = 720
    private const val FRAME_RATE = 30f
    private const val BITRATE = 4_000_000

    fun isVideo(context: Context, uri: Uri): Boolean = context.contentResolver.getType(uri)?.startsWith("video/") == true

    /** What became of a picked video. */
    enum class Taken { Whole, Trimmed, Failed }

    /** Gets a picked video ready and leaves it waiting, like a picked photo. */
    suspend fun importPending(context: Context, uri: Uri, onProgress: (Float) -> Unit): Taken =
        copyIn(context, uri, CoverFiles.pendingStill(context), CoverFiles.pendingVideo(context), onProgress)

    /** Gets a picked video ready straight in, for when several are picked at once. */
    suspend fun import(context: Context, uri: Uri, id: String, onProgress: (Float) -> Unit): Taken =
        copyIn(context, uri, CoverFiles.still(context, id), CoverFiles.video(context, id), onProgress)

    private suspend fun copyIn(context: Context, uri: Uri, still: File, video: File, onProgress: (Float) -> Unit): Taken {
        // Made in side files, so stopping halfway leaves whatever was there before.
        val newVideo = File(context.cacheDir, "cover_video.mp4")
        val newStill = File(context.cacheDir, "cover_video.jpg")
        return try {
            val source = withContext(Dispatchers.IO) { facts(context, uri) }
            val long = source.millis > MAX_SECONDS * 1000L + 500
            shrink(context, uri, source, long, newVideo, onProgress)
            withContext(Dispatchers.IO) {
                val picture = brightestFrame(newVideo) ?: error("No picture in the video")
                newStill.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                still.parentFile?.mkdirs()
                video.parentFile?.mkdirs()
                check(newVideo.renameTo(video) && newStill.renameTo(still)) { "Couldn't keep the video" }
            }
            if (long) Taken.Trimmed else Taken.Whole
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't get the video ready", e)
            Taken.Failed
        } finally {
            newVideo.delete()
            newStill.delete()
        }
    }

    private class Facts(val millis: Long, val shortSide: Int)

    private fun facts(context: Context, uri: Uri): Facts = reading({ setDataSource(context, uri) }) { r ->
        fun number(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
        Facts(
            number(MediaMetadataRetriever.METADATA_KEY_DURATION),
            min(number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)).toInt(),
        )
    }

    /** Saves a silent copy of at most [MAX_SECONDS], no larger than the cover needs. Throws when the phone can't. */
    private suspend fun shrink(context: Context, uri: Uri, source: Facts, trim: Boolean, target: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.Main) {
        coroutineScope {
            val item = MediaItem.Builder().setUri(uri).apply {
                if (trim) setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(MAX_SECONDS * 1000L).build())
            }.build()
            val effects = buildList<Effect> {
                add(FrameDropEffect.createDefaultFrameDropEffect(FRAME_RATE))
                // Never larger than it was.
                if (source.shortSide > SHORT_SIDE) add(Presentation.createForShortSide(SHORT_SIDE))
            }
            val edited = EditedMediaItem.Builder(item).setRemoveAudio(true).setEffects(Effects(emptyList(), effects)).build()
            val work = Composition.Builder(EditedMediaItemSequence.Builder(edited).build()).apply {
                // HDR videos look washed out in a normal window, so they become normal ones.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            }.build()

            val done = CompletableDeferred<Unit>()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(BITRATE).build())
                        .build(),
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        done.completeExceptionally(exportException)
                    }
                })
                .build()
            val ticks = launch {
                val holder = ProgressHolder()
                while (true) {
                    delay(200)
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                }
            }
            try {
                transformer.start(work, target.path)
                done.await()
            } finally {
                ticks.cancel()
                if (!done.isCompleted) transformer.cancel()
            }
        }
    }

    /**
     * The still for a video. The shade behind the words on the Lịch âm cover is worked out from it, so it has to be one of
     * the brighter moments: a dark one would leave the words hard to read later in the video.
     */
    private fun brightestFrame(video: File): Bitmap? = reading({ setDataSource(video.path) }) { r ->
        val millis = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        var best: Bitmap? = null
        var bestLight = -1f
        for (i in 0 until 5) {
            val frame = r.getFrameAtTime(millis * 1000L * i / 5, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
            val light = brightness(frame)
            if (light > bestLight) { best = frame; bestLight = light }
        }
        best
    }

    private fun brightness(frame: Bitmap): Float {
        val n = 16
        val px = IntArray(n * n)
        Bitmap.createScaledBitmap(frame, n, n, true).getPixels(px, 0, n, 0, 0, n, n)
        return px.map { Color.luminance(it) }.average().toFloat()
    }

    private inline fun <T> reading(open: MediaMetadataRetriever.() -> Unit, read: (MediaMetadataRetriever) -> T): T {
        val r = MediaMetadataRetriever()
        try {
            r.open()
            return read(r)
        } finally {
            r.release()
        }
    }
}

/** How far a cover video has played, in milliseconds. */
class CoverClock { var position = 0 }

/**
 * Plays one cover video, silent and over and over. It holds the phone's video decoder only while Purr Widgets is
 * on screen: [update] with active false lets go of it, and the next start carries on from the same moment. Each tab
 * has its own player, and [clock] is what they share, so the video also carries on from tab to tab.
 */
class CoverPlayer(private val file: File, private val clock: CoverClock) {
    /** True once the video's own picture is on screen; until then the still has to be. */
    var showing by mutableStateOf(false)
        private set

    val isOpen: Boolean get() = player != null
    val isPlaying: Boolean get() = prepared && player?.isPlaying == true

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var failed = false
    private var active = false
    private var play = false

    fun update(active: Boolean, play: Boolean) {
        this.active = active
        this.play = play
        // Coming back to Purr Widgets is a fresh chance for a video that couldn't play.
        if (!active) failed = false
        sync()
    }

    fun attach(texture: SurfaceTexture) {
        surface = Surface(texture)
        sync()
    }

    fun detach() {
        close()
        surface?.release()
        surface = null
    }

    private fun sync() {
        if (!active || failed || surface == null) return close()
        val p = player
        when {
            p == null -> if (play) open()
            !prepared || p.isPlaying == play -> {}
            play -> p.start()
            else -> p.pause()
        }
    }

    private fun open() {
        val p = MediaPlayer()
        player = p
        try {
            p.setDataSource(file.path)
            p.setSurface(surface)
            p.setVolume(0f, 0f)
            p.isLooping = true
            p.setOnPreparedListener {
                prepared = true
                if (clock.position > 0) it.seekTo(clock.position.toLong(), MediaPlayer.SEEK_CLOSEST)
                sync()
            }
            p.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) showing = true
                false
            }
            p.setOnErrorListener { _, what, extra -> fail("$what, $extra"); true }
            p.prepareAsync()
        } catch (e: Exception) {
            fail(e.toString())
        }
    }

    private fun fail(why: String) {
        Log.w(TAG, "Couldn't play ${file.name}: $why")
        failed = true
        clock.position = 0
        close()
    }

    private fun close() {
        showing = false
        val p = player ?: return
        if (prepared && !failed) clock.position = p.currentPosition
        player = null
        prepared = false
        p.release()
    }
}

/** The moving part of a cover video. Draw its still over this until [CoverPlayer.showing]. */
@Composable
fun CoverVideoLayer(player: CoverPlayer, ref: CoverRef, width: Int, height: Int, play: Boolean) {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val allowed = !animationsRemoved() && !savingPower()
    val active = allowed && state.isAtLeast(Lifecycle.State.STARTED)
    val playing = play && state.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(player, active, playing) { player.update(active, playing) }
    AndroidView(
        factory = { VideoTexture(it, player) },
        update = { it.place(ref, width, height) },
        onRelease = { player.detach() },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Shows the video's frames, placed the way [drawCover] places a still. */
internal class VideoTexture(context: Context, val player: CoverPlayer) : TextureView(context) {
    private var ref = CoverRef("")
    private var videoW = 0
    private var videoH = 0

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        surfaceTextureListener = object : SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = player.attach(texture)
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {}
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                player.detach()
                return true
            }
        }
    }

    fun place(ref: CoverRef, width: Int, height: Int) {
        this.ref = ref
        videoW = width
        videoH = height
        fit()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    private fun fit() {
        if (width == 0 || height == 0 || videoW == 0 || videoH == 0) return
        val f = ref.frame(videoW, videoH, width.toFloat(), height.toFloat())
        // Without this the video is stretched to the view's own shape.
        setTransform(Matrix().apply {
            setScale(f.width / width, f.height / height)
            postTranslate(f.left, f.top)
        })
    }
}

/** True while the phone's Battery Saver is on. */
@Composable
private fun savingPower(): Boolean {
    val context = LocalContext.current
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { saving = power.isPowerSaveMode }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return saving
}

/** True when Android's Remove animations setting is on. */
@Composable
private fun animationsRemoved(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
