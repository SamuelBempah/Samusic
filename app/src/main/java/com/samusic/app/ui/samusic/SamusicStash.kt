package com.samusic.app.ui.samusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.session.MediaController
import coil3.compose.AsyncImage
import com.samusic.app.playback.AudioCache
import com.samusic.app.playback.playSongs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * **Samusic Stash** — the songs you keep coming back to, kept on the phone so
 * they play with no connection even though they were never downloaded.
 *
 * It is a playlist the app builds itself: whatever the song cache holds from
 * your heavy rotation (see [SamusicPrefs.applyKept]). Offline it comes
 * forward on its own as a pill at the top of the app; any time, the Stash
 * chip on Home opens it.
 */
object Stash {
    val open = MutableStateFlow(false)
    val offline = MutableStateFlow(false)
    val songs = MutableStateFlow<List<AudioCache.CachedSong>>(emptyList())

    /** Plays a list the way the rest of the app does; set by the main screen. */
    var play: ((List<com.samusic.app.data.model.Song>, Int) -> Unit)? = null

    suspend fun refresh() {
        songs.value = runCatching { AudioCache.cachedSongs() }.getOrDefault(emptyList())
    }
}

private val Ink = androidx.compose.ui.graphics.Color(0xFF0D0B0A)

/** Mounted once over the app: follows the connection, offers and shows the Stash. */
@Composable
fun StashHost() {
    val open by Stash.open.collectAsState()
    val offline by Stash.offline.collectAsState()
    val songs by Stash.songs.collectAsState()

    LaunchedEffect(Unit) {
        Stash.refresh()
        var was = false
        while (true) {
            val now = AudioCache.isOffline()
            if (now != was) {
                was = now
                Stash.offline.value = now
                Stash.refresh()
            }
            delay(2_500)
        }
    }
    LaunchedEffect(open) { if (open) Stash.refresh() }

    if (open) StashDialog(songs = songs, offline = offline) { Stash.open.value = false }
}

@Composable
private fun StashDialog(songs: List<AudioCache.CachedSong>, offline: Boolean, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    // Offline only whole songs can play; online a partial one streams the rest.
    val shown = if (offline) songs.filter { it.complete } else songs
    val ready = songs.count { it.complete }

    fun play(list: List<AudioCache.CachedSong>, index: Int, shuffle: Boolean) {
        val queue = (if (shuffle) list.shuffled() else list).map { it.song }
        Stash.play?.invoke(queue, if (shuffle) 0 else index)
        onClose()
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Offline Stash",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = androidx.compose.ui.graphics.Color(0xFFF3EDE2),
                        )
                        Text(
                            if (offline) "You're offline — these play without a connection."
                            else "Songs saved on this phone as you listen, ready for when the signal drops.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) { Text("✕", fontSize = 18.sp, color = scheme.onSurfaceVariant) }
                }
                Spacer(Modifier.size(14.dp))
                if (shown.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "Nothing here yet.\nSongs you play are kept here automatically.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StashButton("▶  Play all", filled = true) { play(shown, 0, false) }
                        StashButton("🔀  Shuffle", filled = false) { play(shown, 0, true) }
                    }
                    Text(
                        "$ready ready offline" + if (!offline && shown.size > ready) " · ${shown.size - ready} partly cached" else "",
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    LazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(shown, key = { _, it -> it.song.videoId }) { index, cached ->
                            val song = cached.song
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { play(shown, index, false) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = song.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceVariant),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = androidx.compose.ui.graphics.Color(0xFFF3EDE2),
                                    )
                                    Text(
                                        song.artist,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    if (cached.complete) "Ready" else "Partial",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cached.complete) scheme.primary else scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StashButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (filled) scheme.primary else scheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (filled) scheme.onPrimary else scheme.onSurface,
        )
    }
}

/** The Offline Stash as a playlist card — what the home feed shows instead of an empty "no connection". */
@Composable
fun OfflineStashCard() {
    val offline by Stash.offline.collectAsState()
    val songs by Stash.songs.collectAsState()
    val ready = songs.filter { it.complete }
    if (!offline || ready.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 18.dp)
            .clip(shape)
            .background(scheme.surfaceVariant)
            .border(1.dp, scheme.primary.copy(alpha = 0.45f), shape)
            .clickable { Stash.open.value = true }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Four covers, like any playlist's.
        Column(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp))) {
            val covers = ready.take(4).map { it.song.thumbnailUrl }
            for (r in 0..1) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (c in 0..1) {
                        AsyncImage(
                            model = covers.getOrNull(r * 2 + c),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxSize().background(scheme.surface),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Offline Stash",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                "Playlist · ${ready.size} songs",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Text(
                "Plays with no internet",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
            )
        }
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) { Text("▶", fontSize = 18.sp, color = scheme.onPrimary) }
    }
}
