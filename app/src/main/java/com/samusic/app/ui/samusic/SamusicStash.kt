package com.samusic.app.ui.samusic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.samusic.app.playback.AudioCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** The Offline Stash's page id: an ordinary playlist page whose songs are the song cache's. */
const val STASH_BROWSE_ID = "samusic:stash"

/**
 * **Offline Stash** — the songs saved on the phone as you listen, so they play
 * with no connection even though they were never downloaded. It is a playlist
 * like any other: it opens the app's own playlist page.
 */
object Stash {
    val offline = MutableStateFlow(false)
    val songs = MutableStateFlow<List<AudioCache.CachedSong>>(emptyList())

    /** Opens the playlist page; set by the main screen. */
    var openPage: (() -> Unit)? = null

    /** Opens a downloaded playlist or album page; set by the main screen. */
    var openDownloaded: ((com.samusic.app.download.SavedCollection) -> Unit)? = null

    /** At most this many songs; the rest make way for the ones listened to most. */
    const val MAX_SONGS = 50

    /** Plays before a song earns a place. */
    const val REPEATS = 2

    private fun count(id: String) = SamusicPrefs.playCount(id)

    /**
     * The Stash proper out of everything the cache holds: songs played
     * [REPEATS]+ times, best first, [MAX_SONGS] at most. A song played once is only cache.
     */
    fun pick(all: List<AudioCache.CachedSong>): List<AudioCache.CachedSong> {
        return all.filter { count(it.song.videoId) >= REPEATS }
            .sortedWith(
                compareByDescending<AudioCache.CachedSong> { count(it.song.videoId) }
                    .thenByDescending { it.lastUsedMs },
            )
            .take(MAX_SONGS)
    }

    suspend fun refresh() {
        val all = runCatching { AudioCache.cachedSongs() }.getOrDefault(emptyList())
        songs.value = pick(all)
    }

    /**
     * Clears what no longer belongs: songs that were never repeated, and anything past
     * [MAX_SONGS]. Run on start, so a stash that grew under the old rules is trimmed on update.
     * Anything touched in the last few minutes is left alone, since it may be playing or queued.
     */
    suspend fun purge() {
        val all = runCatching { AudioCache.cachedSongs() }.getOrDefault(emptyList())
        val keep = pick(all).map { it.song.videoId }.toSet()
        val recent = System.currentTimeMillis() - 10 * 60_000L
        for (c in all) {
            if (c.song.videoId in keep || c.lastUsedMs > recent) continue
            runCatching { AudioCache.remove(c.song.videoId) }
        }
        refresh()
    }
}

/** Mounted once over the app: follows the connection and keeps the Stash's contents current. */
@Composable
fun StashHost() {
    LaunchedEffect(Unit) {
        runCatching { Stash.purge() }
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
}

/**
 * What opens with no connection, as playlist rows on the home feed: the Offline Stash when it has
 * songs, then every playlist or album downloaded whole.
 */
@Composable
fun OfflineStashCard() {
    val offline by Stash.offline.collectAsState()
    val songs by Stash.songs.collectAsState()
    val saved by com.samusic.app.download.Downloads.saved.collectAsState()
    val records by com.samusic.app.download.Downloads.collections.collectAsState()
    if (!offline) return
    val ready = songs.filter { it.complete }
    val downloaded = remember(saved, records) { com.samusic.app.download.Downloads.savedReleases(saved) }
    if (ready.isEmpty() && downloaded.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    if (ready.isNotEmpty()) {
        OfflineRow("Offline Stash", "Playlist · ${ready.size} songs", { Stash.openPage?.invoke() }) {
            StashCover(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), label = false)
        }
    }
    downloaded.forEach { c ->
        val have = c.videoIds.count { it in saved }
        OfflineRow(c.title, "${if (c.playlist) "Playlist" else "Album"} · $have songs downloaded", { Stash.openDownloaded?.invoke(c) }) {
            AsyncImage(
                model = c.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceVariant),
            )
        }
    }
}

@Composable
private fun OfflineRow(title: String, subtitle: String, onClick: () -> Unit, cover: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = scheme.onBackground, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/**
 * The Offline Stash's own cover: an ember-to-plum gradient with soft rings
 * rippling out from a pair of headphones, like a signal that never needed one.
 * Drawn, not downloaded, so it is there with no connection too.
 */
@Composable
fun StashCover(modifier: Modifier = Modifier, label: Boolean = true) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(
                Brush.linearGradient(
                    0f to Color(0xFFFF9A4D),
                    0.5f to Color(0xFFE2562F),
                    1f to Color(0xFF3B1233),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                ),
            )
            // Rings from the centre, fading as they go.
            val c = Offset(size.width / 2f, size.height * 0.46f)
            for (i in 1..4) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.20f - i * 0.04f),
                    radius = size.minDimension * (0.16f + i * 0.13f),
                    center = c,
                    style = Stroke(width = size.minDimension * 0.012f),
                )
            }
            // A soft light from the top corner.
            drawRect(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.2f, 0f),
                    radius = size.minDimension * 0.9f,
                ),
            )
        }
        Icon(
            Icons.Rounded.Headphones,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.fillMaxWidth(0.42f).aspectRatio(1f),
        )
        if (label) {
            Text(
                "OFFLINE  ·  STASH",
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
