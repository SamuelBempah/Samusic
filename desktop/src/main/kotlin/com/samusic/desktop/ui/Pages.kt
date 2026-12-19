package com.samusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.material.icons.rounded.Download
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

/** One numbered row of a song list; lists are lazy, so a 300-song playlist only builds what is on screen. */
@Composable
private fun SongItem(songs: List<Song>, i: Int, numbered: Boolean = true) {
    val s = songs[i]
    val cur by Player.current.collectAsState()
    val liked by Library.liked.songs.collectAsState()
    SongRow(
        s, if (numbered) i else null, playing = cur?.videoId == s.videoId,
        liked = liked.any { it.videoId == s.videoId },
        onPlay = { Player.playQueue(songs, i) },
        onLike = { toggleLike(s) },
        onPlayNext = { Player.playNext(s) },
        onQueue = { Player.enqueue(s) },
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.songItems(songs: List<Song>, numbered: Boolean = true) {
    itemsIndexed(songs, key = { i, s -> "$i:${s.videoId}" }) { i, _ -> SongItem(songs, i, numbered) }
}

@Composable
fun SearchPage(initial: String) {
    var text by remember { mutableStateOf(initial) }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var results by remember { mutableStateOf<List<SearchResult>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitted by remember { mutableStateOf(initial) }
    var attempt by remember { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    var past by remember { mutableStateOf(com.samusic.desktop.data.Prefs.str("searches", "").split('\n').filter { it.isNotBlank() }) }
    fun noteSearch(q: String) {
        past = (listOf(q) + past.filter { !it.equals(q, true) }).take(10)
        com.samusic.desktop.data.Prefs.setStr("searches", past.joinToString("\n"))
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // Search as you type, a beat after you stop; Enter searches at once.
    LaunchedEffect(text) { if (text.trim().length >= 2 && text.trim() != submitted) { kotlinx.coroutines.delay(450); submitted = text.trim() } }
    LaunchedEffect(submitted, filter, attempt) {
        if (submitted.isBlank()) { results = null; return@LaunchedEffect }
        results = null; error = null
        Feed.search(submitted, filter).fold({ results = it; if (it.isNotEmpty()) noteSearch(submitted) }, { error = it.message ?: "Search failed"; results = emptyList() })
    }
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = pad) {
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
            submitted.isBlank() -> item {
                if (past.isEmpty()) Hint("Type something and press Enter.") else Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                        Text("Recent searches", style = MaterialTheme.typography.titleMedium, color = Ink.Muted, modifier = Modifier.weight(1f))
                        Pill("Clear", { past = emptyList(); com.samusic.desktop.data.Prefs.setStr("searches", "") })
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        past.forEach { q -> Chip(q, false) { text = q; submitted = q } }
                    }
                }
            }
            r == null -> item { Loading() }
            r.isEmpty() -> item { Problem(error ?: "No results for “$submitted”") { attempt++ } }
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
        { Player.play(s) }, { toggleLike(s) }, { Player.playNext(s) }, { Player.enqueue(s) })
}

@Composable
private fun BrowseLine(title: String, sub: String, img: String?, onClick: () -> Unit) {
    Lift(Modifier.fillMaxWidth(), onClick, amount = 1f) { hovered ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (hovered) Ink.Text.copy(alpha = 0.06f) else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(img, Modifier.size(44.dp), radius = 8.dp, px = 120)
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
    var attempt by remember(route) { mutableStateOf(0) }
    LaunchedEffect(route, attempt) {
        err = null
        if (route.type == BrowseType.ARTIST) {
            Feed.artist(route.browseId).fold(
                { songs = it.songs; shelves = it.sections; about = it.description },
                { err = it.message; songs = emptyList() },
            )
        } else {
            Feed.songsOf(route.browseId).fold({ songs = it }, { err = it.message; songs = emptyList() })
        }
    }
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 26.dp), verticalAlignment = Alignment.Bottom) {
                Cover(route.cover, Modifier.size(220.dp), radius = if (route.type == BrowseType.ARTIST) 200.dp else 18.dp, px = 480)
                Column(Modifier.padding(start = 28.dp)) {
                    Text(route.type.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = Ink.Ember)
                    Text(route.title, style = MaterialTheme.typography.displaySmall, color = Ink.Text, maxLines = 2)
                    if (route.subtitle.isNotBlank()) Text(route.subtitle, style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val s = songs
                        Pill("Play", { if (!s.isNullOrEmpty()) Player.playQueue(s, 0) }, filled = true, icon = Icons.Rounded.PlayArrow)
                        Pill("Shuffle", { if (!s.isNullOrEmpty()) { Player.playQueue(s.shuffled(), 0) } }, icon = Icons.Rounded.Shuffle)
                        if (route.type != BrowseType.ARTIST) {
                            val busy by com.samusic.desktop.data.Downloads.active.collectAsState()
                            val done by com.samusic.desktop.data.Downloads.songs.collectAsState()
                            val ids = s.orEmpty().map { it.videoId }
                            val left = ids.count { id -> id in busy }
                            val all = ids.isNotEmpty() && ids.all { id -> done.any { it.videoId == id } }
                            Pill(when { left > 0 -> "Downloading… $left left"; all -> "Downloaded"; else -> "Download" }, {
                                if (!s.isNullOrEmpty() && left == 0 && !all) com.samusic.desktop.data.Downloads.downloadAll(s, route.title, route.title)
                            }, icon = Icons.Rounded.Download)
                        }
                        val signed by com.samusic.desktop.auth.Account.signedIn.collectAsState()
                        val mine by com.samusic.desktop.data.Playlists.mine.collectAsState()
                        var on by remember(route) { mutableStateOf(false) }
                        if (signed && route.type == BrowseType.ARTIST) Pill(if (on) "Subscribed" else "Subscribe", { on = !on; com.samusic.desktop.data.Playlists.subscribe(route.browseId, on) })
                        if (signed && route.type == BrowseType.PLAYLIST && route.browseId.startsWith("VL")) {
                            val own = mine.firstOrNull { it.browseId == route.browseId }
                            if (own != null) Pill("Delete", { com.samusic.desktop.data.Playlists.delete(own); Nav.back() })
                            else Pill(if (on) "Saved" else "Save", { on = !on; com.samusic.desktop.data.Playlists.save(route.browseId.removePrefix("VL"), on) })
                        }
                    }
                }
            }
        }
        val s = songs
        when {
            s == null -> item { Loading() }
            s.isEmpty() -> item { Problem(err ?: "Nothing to show") { songs = null; attempt++ } }
            else -> songItems(s)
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
    val signedIn by com.samusic.desktop.auth.Account.signedIn.collectAsState()
    val lib by com.samusic.desktop.auth.Account.library.collectAsState()
    var hist by remember { mutableStateOf<List<Song>>(emptyList()) }
    LaunchedEffect(t, signedIn) { if (t == 4 && signedIn) YtHistory.load()?.let { hist = it } }
    val list = when (t) { 0 -> liked; 1 -> recent; 2 -> lib?.likedSongs.orEmpty(); 4 -> hist; else -> emptyList() }
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            Text("Your library", style = MaterialTheme.typography.displaySmall, color = Ink.Text)
            Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Liked · ${liked.size}", t == 0) { t = 0 }
                Chip("Recently played", t == 1) { t = 1 }
                if (signedIn) { Chip("YouTube Music likes", t == 2) { t = 2 }; Chip("Playlists & albums", t == 3) { t = 3 }; Chip("YouTube history", t == 4) { t = 4 } }
                Box(Modifier.weight(1f))
                if (list.isNotEmpty()) Pill("Play all", { Player.playQueue(list, 0) }, filled = true, icon = Icons.Rounded.PlayArrow)
            }
        }
        if (t == 3) {
            val shelves = lib?.shelves.orEmpty()
            if (shelves.isEmpty()) item { Hint("Loading your library…") } else items(shelves) { Shelf(it) }
        } else if (list.isEmpty()) item { Hint(if (t == 0) "Tap the heart on a song and it lands here." else if (t == 1) "Songs you play show up here." else "Nothing here yet.") }
        else songItems(list)
    }
}

/** Likes locally, and on YouTube Music too when signed in. */
fun toggleLike(s: Song) {
    val was = Library.liked.contains(s.videoId)
    Library.liked.toggle(s)
    com.samusic.desktop.auth.Account.rate(s, !was)
}

@Composable
fun ExplorePage() {
    var sections by remember { mutableStateOf<List<com.samusic.app.data.model.MoodGenreSection>?>(null) }
    LaunchedEffect(Unit) { Feed.moods().fold({ sections = it }, { sections = emptyList() }) }
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { Text("Explore", style = MaterialTheme.typography.displaySmall, color = Ink.Text, modifier = Modifier.padding(bottom = 6.dp)) }
        item { Text("Moods and genres, picked by YouTube Music", style = MaterialTheme.typography.titleMedium, color = Ink.Muted, modifier = Modifier.padding(bottom = 26.dp)) }
        val list = sections
        if (list == null) item { Loading() } else if (list.isEmpty()) item { Problem("Couldn't load Explore") { Nav.go(Route.Explore) } }
        else list.forEach { sec ->
            item { SectionTitle(sec.title, null, Modifier.padding(bottom = 12.dp)) }
            item {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 30.dp)) {
                    sec.items.forEachIndexed { i, m ->
                        val hue = androidx.compose.ui.graphics.Color.hsv(((m.title.hashCode().mod(360)).toFloat()), 0.55f, 0.55f)
                        val tint = m.stripeColor?.let { androidx.compose.ui.graphics.Color(it.toInt()) } ?: hue
                        Lift(Modifier.width(210.dp).height(78.dp), { Nav.go(Route.Mood(m.title, m.browseId, m.params)) }) { hovered ->
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(tint.copy(alpha = if (hovered) 0.95f else 0.8f), Ink.Surface)))) {
                                Text(m.title, style = MaterialTheme.typography.titleMedium, color = Ink.Text, modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp), maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoodPage(r: Route.Mood) {
    var shelves by remember(r) { mutableStateOf<List<HomeShelf>?>(null) }
    LaunchedEffect(r) { Feed.moodShelves(r.browseId, r.params).fold({ shelves = it }, { shelves = emptyList() }) }
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { Text(r.title, style = MaterialTheme.typography.displaySmall, color = Ink.Text, modifier = Modifier.padding(bottom = 26.dp)) }
        val l = shelves
        if (l == null) item { Loading() } else if (l.isEmpty()) item { Problem("Nothing here") { Nav.back() } } else items(l) { Shelf(it) }
    }
}

private object YtHistory {
    suspend fun load(): List<Song>? = com.samusic.app.data.YtMusicRepository.history().getOrNull()
}
