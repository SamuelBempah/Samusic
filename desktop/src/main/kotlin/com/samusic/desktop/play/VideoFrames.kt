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
            val view = MediaView(p)
            view.fitWidth = width.toDouble()
            view.fitHeight = height.toDouble()
            view.isPreserveRatio = true
            val scene = Scene(Group(view), width.toDouble(), height.toDouble())
            val image = WritableImage(width, height)
            val pixels = IntArray(width * height)
            val params = SnapshotParameters()
            var last = 0L
            val every = 1_000_000_000L / fps
            timer = object : AnimationTimer() {
                override fun handle(now: Long) {
                    if (mine != generation || now - last < every) return
                    last = now
                    if (p.status != MediaPlayer.Status.PLAYING && p.status != MediaPlayer.Status.PAUSED) return
                    view.snapshot(params, image)
                    image.pixelReader.getPixels(0, 0, width, height, PixelFormat.getIntArgbPreInstance(), pixels, 0, width)
                    _frame.value = toBitmap(pixels)
                }
            }.also { it.start() }
            p.setOnReady {
                if (mine != generation) return@setOnReady
                val w = media.width.toFloat()
                val h = media.height.toFloat()
                if (w > 0 && h > 0) _aspect.value = w / h
                if (startMs > 0) p.seek(Duration.millis(startMs.toDouble()))
                if (playing) p.play() else p.pause()
            }
            p.setOnError { if (mine == generation) onFail(p.error?.message ?: "Video failed") }
            p.setOnEndOfMedia { if (mine == generation) p.seek(Duration.ZERO) }
            // Held so the scene (and the view in it) isn't collected.
            keep = scene
            player = p
        }
    }

    private var keep: Scene? = null

    private fun toBitmap(pixels: IntArray): ImageBitmap {
        val bmp = Bitmap()
        bmp.allocPixels(ImageInfo(ColorInfo(ColorType.BGRA_8888, ColorAlphaType.PREMUL, null), width, height))
        val bytes = java.nio.ByteBuffer.allocate(pixels.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bytes.asIntBuffer().put(pixels)
        bmp.installPixels(bytes.array())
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
