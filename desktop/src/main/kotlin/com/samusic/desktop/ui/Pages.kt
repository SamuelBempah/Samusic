package com.samusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.samusic.app.data.model.BrowseType
import com.samusic.app.data.model.HomeShelf
import com.samusic.app.data.model.SearchFilter
import com.samusic.app.data.model.SearchResult
import com.samusic.app.data.model.ShelfItem
import com.samusic.app.data.model.Song
import com.samusic.desktop.data.Feed
import com.samusic.desktop.data.Library
import com.samusic.desktop.play.Player

private val pad = PaddingValues(start = 36.dp, end = 36.dp, top = 12.dp, bottom = 150.dp)

@Composable
private fun SongList(songs: List<Song>, numbered: Boolean = true) {
    val cur by Player.current.collectAsState()
    val liked by Library.liked.songs.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        songs.forEachIndexed { i, s ->
            SongRow(
                s, if (numbered) i else null, playing = cur?.videoId == s.videoId,
                liked = liked.any { it.videoId == s.videoId },
                onPlay = { Player.playQueue(songs, i) },
                onLike = { Library.liked.toggle(s) },
                onPlayNext = { Player.playNext(s) },
                onQueue = { Player.enqueue(s) },
            )
        }
    }
}

@Composable
fun SearchPage(initial: String) {
    var text by remember { mutableStateOf(initial) }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var results by remember { mutableStateOf<List<SearchResult>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitted by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(submitted, filter) {
        if (submitted.isBlank()) { results = null; return@LaunchedEffect }
        results = null; error = null
        Feed.search(submitted, filter).fold({ results = it }, { error = it.message ?: "Search failed"; results = emptyList() })
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Ink.Surface).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = Ink.Muted, modifier = Modifier.size(22.dp))
                Box(Modifier.padding(start = 14.dp)) {
                    if (text.isEmpty()) Text("Search songs, albums, artists", style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
                    BasicTextField(
                        text, { text = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink.Text),
                        cursorBrush = SolidColor(Ink.Ember),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitted = text.trim() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
            LazyRow(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchFilter.entries.filter { !it.requiresAuth }) { f -> Chip(f.label, f == filter) { filter = f } }
            }
        }
        val r = results
        when {
            submitted.isBlank() -> item { Hint("Type something and press Enter.") }
            r == null -> item { Loading() }
            r.isEmpty() -> item { Problem(error ?: "No results for “$submitted”") { submitted = "$submitted " .trim() ; filter = filter } }
            else -> items(r) { row ->
                when (row) {
                    is SearchResult.TopTrack -> TrackLine(row.song)
                    is SearchResult.Track -> TrackLine(row.song)
                    is SearchResult.Browse -> BrowseLine(row.item.title, row.item.subtitle, row.item.thumbnailUrl) {
                        Nav.go(Route.Detail(row.item.browseId, row.item.title, row.item.subtitle, row.item.thumbnailUrl, row.item.type))
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
    }
}

@Composable
private fun TrackLine(s: Song) {
    val cur by Player.current.collectAsState()
    val liked by Library.liked.songs.collectAsState()
    SongRow(s, null, cur?.videoId == s.videoId, liked.any { it.videoId == s.videoId },
        { Player.play(s) }, { Library.liked.toggle(s) }, { Player.playNext(s) }, { Player.enqueue(s) })
}

@Composable
private fun BrowseLine(title: String, sub: String, img: String?, onClick: () -> Unit) {
    Lift(Modifier.fillMaxWidth(), onClick, amount = 1f) { hovered ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (hovered) Ink.Text.copy(alpha = 0.06f) else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(img, Modifier.size(44.dp), radius = 8.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1)
            }
        }
    }
}

@Composable
fun DetailPage(route: Route.Detail) {
    var songs by remember(route) { mutableStateOf<List<Song>?>(null) }
    var shelves by remember(route) { mutableStateOf<List<HomeShelf>>(emptyList()) }
    var about by remember(route) { mutableStateOf<String?>(null) }
    var err by remember(route) { mutableStateOf<String?>(null) }
    LaunchedEffect(route) {
        if (route.type == BrowseType.ARTIST) {
            Feed.artist(route.browseId).fold(
                { songs = it.songs; shelves = it.sections; about = it.description },
                { err = it.message; songs = emptyList() },
            )
        } else {
            Feed.songsOf(route.browseId).fold({ songs = it }, { err = it.message; songs = emptyList() })
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 26.dp), verticalAlignment = Alignment.Bottom) {
                Cover(route.cover, Modifier.size(220.dp), radius = if (route.type == BrowseType.ARTIST) 200.dp else 18.dp)
                Column(Modifier.padding(start = 28.dp)) {
                    Text(route.type.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = Ink.Ember)
                    Text(route.title, style = MaterialTheme.typography.displaySmall, color = Ink.Text, maxLines = 2)
                    if (route.subtitle.isNotBlank()) Text(route.subtitle, style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val s = songs
                        Pill("Play", { if (!s.isNullOrEmpty()) Player.playQueue(s, 0) }, filled = true, icon = Icons.Rounded.PlayArrow)
                        Pill("Shuffle", { if (!s.isNullOrEmpty()) { Player.playQueue(s.shuffled(), 0) } }, icon = Icons.Rounded.Shuffle)
                    }
                }
            }
        }
        val s = songs
        when {
            s == null -> item { Loading() }
            s.isEmpty() -> item { Problem(err ?: "Nothing to show") { Nav.back() } }
            else -> item { SongList(s) }
        }
        about?.takeIf { it.isNotBlank() }?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, modifier = Modifier.padding(top = 28.dp)) } }
        items(shelves) { Box(Modifier.padding(top = 28.dp)) { Shelf(it) } }
    }
}

@Composable
fun LibraryPage(tab: Int) {
    var t by remember { mutableStateOf(tab) }
    val liked by Library.liked.songs.collectAsState()
    val recent by Library.recent.songs.collectAsState()
    val list = if (t == 0) liked else recent
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            Text("Your library", style = MaterialTheme.typography.displaySmall, color = Ink.Text)
            Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Liked · ${liked.size}", t == 0) { t = 0 }
                Chip("Recently played", t == 1) { t = 1 }
                Box(Modifier.weight(1f))
                if (list.isNotEmpty()) Pill("Play all", { Player.playQueue(list, 0) }, filled = true, icon = Icons.Rounded.PlayArrow)
            }
        }
        if (list.isEmpty()) item { Hint(if (t == 0) "Tap the heart on a song and it lands here." else "Songs you play show up here.") }
        else item { SongList(list) }
    }
}
