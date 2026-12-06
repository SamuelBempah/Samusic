package com.samusic.desktop.play

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import javafx.animation.AnimationTimer
import javafx.scene.Group
import javafx.scene.Scene
import javafx.scene.SnapshotParameters
import javafx.scene.image.PixelFormat
import javafx.scene.image.WritableImage
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.util.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/**
 * Plays a silent video through JavaFX Media and turns its frames into images
 * Compose can draw — the picture behind the cover.
 *
 * JavaFX can only draw video into its own scene graph, so each frame is read
 * back from an off-screen scene a few times a second and handed over as a bitmap.
 */
class VideoFrames(
    private val width: Int = 960,
    private val height: Int = 540,
    private val fps: Int = 24,
) {
    private var player: MediaPlayer? = null
    private var timer: AnimationTimer? = null
    private var generation = 0

    private val _frame = MutableStateFlow<ImageBitmap?>(null)

    /** The latest frame, or null until the first has been drawn. */
    val frame: StateFlow<ImageBitmap?> = _frame.asStateFlow()

    private val _aspect = MutableStateFlow(16f / 9f)
    val aspect: StateFlow<Float> = _aspect.asStateFlow()

    /** Shows [url], starting at [startMs]. [onFail] is told when it can't be decoded. */
    fun load(url: String, startMs: Long, playing: Boolean, onFail: (String) -> Unit = {}) {
        val mine = ++generation
        Fx.run {
            release()
            val media = Media(url)
            val p = MediaPlayer(media)
            p.isMute = true
            p.volume = 0.0
            p.setOnReady {
                if (mine != generation) return@setOnReady
                val mw = media.width.toFloat()
                val mh = media.height.toFloat()
                if (mw > 0 && mh > 0) _aspect.value = mw / mh
                // The frame takes the picture's own shape (a phone-shaped canvas is not squeezed into a square).
                val edge = maxOf(width, height)
                val ratio = if (mw > 0 && mh > 0) mw / mh else width.toFloat() / height
                bw = if (ratio >= 1f) edge else (edge * ratio).toInt().coerceAtLeast(2)
                bh = if (ratio >= 1f) (edge / ratio).toInt().coerceAtLeast(2) else edge
                val view = MediaView(p)
                view.fitWidth = bw.toDouble()
                view.fitHeight = bh.toDouble()
                view.isPreserveRatio = true
                val scene = Scene(Group(view), bw.toDouble(), bh.toDouble())
                val image = WritableImage(bw, bh)
                val pixels = IntArray(bw * bh)
                val params = SnapshotParameters()
                var last = 0L
                val every = 1_000_000_000L / fps
                timer = object : AnimationTimer() {
                    override fun handle(now: Long) {
                        if (mine != generation || now - last < every) return
                        last = now
                        if (p.status != MediaPlayer.Status.PLAYING && p.status != MediaPlayer.Status.PAUSED) return
                        view.snapshot(params, image)
                        image.pixelReader.getPixels(0, 0, bw, bh, PixelFormat.getIntArgbPreInstance(), pixels, 0, bw)
                        _frame.value = toBitmap(pixels, bw, bh)
                    }
                }.also { it.start() }
                keep = scene
                if (startMs > 0) p.seek(Duration.millis(startMs.toDouble()))
                if (playing) p.play() else p.pause()
            }
            p.setOnError { if (mine == generation) onFail(p.error?.message ?: "Video failed") }
            p.setOnEndOfMedia { if (mine == generation) p.seek(Duration.ZERO) }
            player = p
        }
    }

    private var scratch = ByteArray(0)
    private var bw = 0
    private var bh = 0

    private var keep: Scene? = null

    private fun toBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap {
        val bmp = Bitmap()
        bmp.allocPixels(ImageInfo(ColorInfo(ColorType.BGRA_8888, ColorAlphaType.PREMUL, null), width, height))
        if (scratch.size != pixels.size * 4) scratch = ByteArray(pixels.size * 4)
        java.nio.ByteBuffer.wrap(scratch).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(pixels)
        bmp.installPixels(scratch.copyOf())
        return bmp.asComposeImageBitmap()
    }

    fun setPlaying(playing: Boolean) = Fx.run { if (playing) player?.play() else player?.pause() }

    /** The picture's own clock, in ms; null while there is none. Read on the JavaFX thread only. */
    fun timeMs(callback: (Long?) -> Unit) = Fx.run { callback(player?.currentTime?.toMillis()?.toLong()) }

    fun seek(ms: Long) = Fx.run { player?.seek(Duration.millis(ms.toDouble())) }

    fun setRate(rate: Double) = Fx.run { player?.rate = rate.coerceIn(0.5, 2.0) }

    private fun release() {
        timer?.stop()
        timer = null
        player?.dispose()
        player = null
        keep = null
    }

    fun stop() {
        generation++
        _frame.value = null
        Fx.run { release() }
    }
}
