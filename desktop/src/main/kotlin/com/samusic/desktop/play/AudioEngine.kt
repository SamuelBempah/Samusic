package com.samusic.desktop.play

import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One song's audio, decoded by JavaFX Media from a local proxy address. */
class AudioEngine(
    private val onEnded: () -> Unit,
    private val onFailed: (String) -> Unit,
) {
    private var player: MediaPlayer? = null
    private var volumeLevel = 0.8
    private var speed = 1.0
    private val gains = DoubleArray(10)
    private var boostDb = 0.0

    private val _position = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _duration.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering.asStateFlow()

    /** Bumped on every load so a stale callback from the previous song is ignored. */
    @Volatile private var generation = 0

    fun load(url: String, play: Boolean = true, startMs: Long = 0L) {
        val mine = ++generation
        _position.value = startMs
        _duration.value = 0L
        _buffering.value = true
        Fx.run {
            player?.let { old -> old.dispose() }
            val media = Media(url)
            val p = MediaPlayer(media)
            p.volume = volumeLevel
            applySound(p)
            p.setOnReady {
                if (mine != generation) return@setOnReady
                _duration.value = media.duration.toMillis().toLong().coerceAtLeast(0L)
                _buffering.value = false
                if (startMs > 0) p.seek(javafx.util.Duration.millis(startMs.toDouble()))
                if (play) p.play()
            }
            p.setOnEndOfMedia { if (mine == generation) onEnded() }
            p.setOnError {
                if (mine == generation) {
                    _buffering.value = false
                    onFailed(p.error?.message ?: "Playback failed")
                }
            }
            p.currentTimeProperty().addListener { _, _, now ->
                if (mine == generation) {
                    val ms = now.toMillis().toLong()
                    if (kotlin.math.abs(ms - _position.value) >= 120) _position.value = ms
                }
            }
            p.statusProperty().addListener { _, _, status ->
                if (mine == generation) _playing.value = status == MediaPlayer.Status.PLAYING
            }
            p.setOnStalled { if (mine == generation) _buffering.value = true }
            p.setOnPlaying { if (mine == generation) _buffering.value = false }
            player = p
        }
    }

    private fun applySound(p: MediaPlayer) {
        runCatching {
            p.rate = speed
            val eq = p.audioEqualizer
            // JavaFX's volume stops at 100%, so extra loudness comes from lifting every equalizer band together.
            eq.isEnabled = boostDb > 0.0 || gains.any { it != 0.0 }
            eq.bands.forEachIndexed { i, b -> if (i < gains.size) b.gain = (gains[i] + boostDb).coerceIn(-24.0, 12.0) }
        }
    }

    /** Extra loudness in dB on top of full volume (0 = off). */
    fun setBoost(db: Double) { boostDb = db.coerceIn(0.0, 12.0); Fx.run { player?.let(::applySound) } }

    fun setSpeed(r: Double) { speed = r.coerceIn(0.5, 2.0); Fx.run { player?.let(::applySound) } }

    /** Ten-band equalizer, gains in dB (JavaFX takes -24..12). */
    fun setBands(g: List<Double>) { g.forEachIndexed { i, v -> if (i < 10) gains[i] = v.coerceIn(-12.0, 12.0) }; Fx.run { player?.let(::applySound) } }

    fun play() = Fx.run { player?.play() }
    fun pause() = Fx.run { player?.pause() }

    fun seek(ms: Long) {
        _position.value = ms
        Fx.run { player?.seek(javafx.util.Duration.millis(ms.toDouble())) }
    }

    fun setVolume(level: Float) {
        volumeLevel = level.toDouble().coerceIn(0.0, 1.0)
        Fx.run { player?.volume = volumeLevel }
    }

    fun stop() {
        generation++
        _playing.value = false
        _buffering.value = false
        Fx.run { player?.dispose(); player = null }
    }
}
