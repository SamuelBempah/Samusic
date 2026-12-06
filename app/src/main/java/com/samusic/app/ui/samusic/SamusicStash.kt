package com.samusic.app.ui.samusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

    suspend fun refresh() {
        songs.value = runCatching { AudioCache.cachedSongs() }.getOrDefault(emptyList())
    }
}

/** Mounted once over the app: follows the connection and keeps the Stash's contents current. */
@Composable
fun StashHost() {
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
}

/** The Offline Stash as a playlist row, where the home feed says there is no connection. */
@Composable
fun OfflineStashCard() {
    val offline by Stash.offline.collectAsState()
    val songs by Stash.songs.collectAsState()
    val ready = songs.filter { it.complete }
    if (!offline || ready.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { Stash.openPage?.invoke() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = ready.first().song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceVariant),
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                "Offline Stash",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onBackground,
            )
            Text(
                "Playlist · ${ready.size} songs",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
