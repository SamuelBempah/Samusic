package com.samusic.app.ui.samusic

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.delay

private val HEADSET_TYPES = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_USB_HEADSET,
)

/**
 * The invisible half of Samusic's extras, all driven by the one player:
 * the listening log, the track-change announcements, smart rewind and
 * auto-play when headphones connect.
 */
@Composable
fun SamusicPlaybackEffects(player: Player?) {
    val context = LocalContext.current
    val headphones by SamusicPrefs.headphonesAutoplay.collectAsStateWithLifecycle()
    val rewind by SamusicPrefs.smartRewind.collectAsStateWithLifecycle()

    // Listening log: five seconds at a time, only while audio is actually playing.
    LaunchedEffect(player) {
        while (true) {
            delay(5_000)
            if (player?.isPlaying == true) SamusicPrefs.addSeconds(5)
        }
    }

    // Track changes (for the banner) and smart rewind after a long pause.
    DisposableEffect(player, rewind) {
        if (player == null) return@DisposableEffect onDispose {}
        var pausedAt = 0L
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (!player.playWhenReady) return
                mediaItem?.mediaMetadata?.let {
                    SamusicBus.announce(it.title?.toString(), (it.artist ?: it.albumArtist)?.toString())
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    pausedAt = SystemClock.elapsedRealtime()
                    return
                }
                val pausedFor = if (pausedAt == 0L) 0L else SystemClock.elapsedRealtime() - pausedAt
                pausedAt = 0L
                if (rewind && pausedFor > 30_000 && player.currentPosition > 4_000) {
                    player.seekTo(player.currentPosition - 3_000)
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Headphones or a Bluetooth speaker connecting starts the music.
    DisposableEffect(player, headphones) {
        if (!headphones || player == null) return@DisposableEffect onDispose {}
        val audio = context.getSystemService(AudioManager::class.java) ?: return@DisposableEffect onDispose {}
        val registeredAt = SystemClock.elapsedRealtime()
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                // Registering reports the devices already connected; only a new one counts.
                if (SystemClock.elapsedRealtime() - registeredAt < 1_500) return
                val headset = addedDevices.any { it.isSink && it.type in HEADSET_TYPES }
                if (headset && !player.isPlaying && player.mediaItemCount > 0) player.play()
            }
        }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
}
