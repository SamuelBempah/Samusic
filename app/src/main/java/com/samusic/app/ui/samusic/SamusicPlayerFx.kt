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
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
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

    val view = LocalView.current
    val tick by SamusicPrefs.hapticTick.collectAsStateWithLifecycle()
    val track = remember { TrackTally() }

    // Listening log: five seconds at a time, only while audio is actually playing.
    // The same beat counts plays (30 s in), milestones, "on repeat" and long sessions.
    LaunchedEffect(player) {
        while (true) {
            delay(5_000)
            val p = player ?: continue
            try {
                if (!p.isPlaying) {
                    track.idle += 5
                    if (track.idle >= 600) track.session = 0
                    continue
                }
                track.idle = 0
                SamusicPrefs.addSeconds(5)
                track.session += 5
                val item = p.currentMediaItem
                val id = item?.mediaId
                if (id != null) {
                    if (id != track.id) track.reset(id)
                    track.secs += 5
                    if (!track.counted && track.secs >= 30) {
                        track.counted = true
                        val meta = item.mediaMetadata
                        val title = meta.title?.toString().orEmpty()
                        val artist = (meta.artist ?: meta.albumArtist)?.toString().orEmpty()
                        SamusicPrefs.recordPlay(id, title, artist)
                        track.run = if (id == track.lastCounted) track.run + 1 else 1
                        track.lastCounted = id
                        if (track.run == 3 && title.isNotBlank()) SamusicBus.announce("On repeat", "$title · 3 plays in a row")
                        else SamusicPrefs.nextMilestone()?.let { SamusicBus.announce("Milestone unlocked", it) }
                    }
                }
                if (SamusicPrefs.breakReminder.value && track.session >= track.nextBreak) {
                    val hours = track.session / 3600
                    SamusicBus.announce("Time for a break?", "You've been listening for $hours hour${if (hours == 1) "" else "s"}")
                    track.nextBreak += 3600
                }
                if (track.session < 7200) track.nextBreak = 7200
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                // The listening log is a nicety; never worth stopping the music for.
            }
        }
    }

    // Track changes (for the banner) and smart rewind after a long pause.
    DisposableEffect(player, rewind, tick) {
        if (player == null) return@DisposableEffect onDispose {}
        var pausedAt = 0L
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // A song coming round again on repeat-one is a new play of it.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) track.reset(mediaItem?.mediaId)
                if (!player.playWhenReady) return
                if (tick) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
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


/** What the listening log knows about the song in front of it. */
private class TrackTally {
    var id: String? = null
    var secs = 0
    var counted = false
    var lastCounted: String? = null
    var run = 0
    var session = 0
    var idle = 0
    var nextBreak = 7200

    fun reset(newId: String?) {
        id = newId
        secs = 0
        counted = false
    }
}
