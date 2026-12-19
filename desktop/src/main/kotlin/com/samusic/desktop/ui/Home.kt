package com.samusic.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.samusic.app.data.model.BrowseType
import com.samusic.app.data.model.HomeShelf
import com.samusic.app.data.model.ShelfItem
import com.samusic.app.data.model.ShelfLayout
import com.samusic.app.data.model.Song
import com.samusic.desktop.data.Feed
import com.samusic.desktop.data.Feed.asSong
import com.samusic.desktop.data.Library
import com.samusic.desktop.play.Player
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Opens a card: a track plays, anything else opens its page. */
fun openItem(item: ShelfItem) {
    val song = item.asSong()
    if (song != null) {
        Player.play(song)
        return
    }
    val id = item.browseId ?: return
    val type = when {
        id.startsWith("UC") -> BrowseType.ARTIST
        id.startsWith("MPREb") || id.startsWith("OLAK") -> BrowseType.ALBUM
        else -> BrowseType.PLAYLIST
    }
    Nav.go(Route.Detail(id, item.title, item.subtitle, item.thumbnailUrl, type))
}

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..22 -> "Good evening"
    else -> "Still up?"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomePage() {
    // Home is remembered for ten minutes, so coming back to it is instant and nothing reloads under you.
    val sess by Feed.session.collectAsState()
    val cached = remember(sess) { Feed.peek<com.samusic.app.data.model.HomeFeed>(Feed.HOME) }
    var shelves by remember(sess) { mutableStateOf(cached?.shelves) }
    var error by remember(sess) { mutableStateOf<String?>(null) }
    var token by remember(sess) { mutableStateOf(cached?.continuation) }
    var loadingMore by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val recent by Library.recent.songs.collectAsState()
    val state = rememberLazyListState()

    fun load(force: Boolean) {
        error = null
        if (shelves.isNullOrEmpty()) shelves = null
        scope.launch {
            Feed.home(force).fold(
                onSuccess = { shelves = it.shelves; token = it.continuation },
                onFailure = { if (shelves == null) { error = it.message ?: "Couldn't load"; shelves = emptyList() } },
            )
        }
    }
    LaunchedEffect(sess) { load(force = false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize().smoothWheel(state), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 36.dp, end = 36.dp, top = 8.dp, bottom = 150.dp)) {
            item(key = "stash") { OfflineStashCard() }
            item(key = "hero") { Hero(recent) }
            recent.firstOrNull()?.let { r -> item(key = "featured") { Featured(r) } }
            val list = shelves
            when {
                list == null -> item { Loading() }
                list.isEmpty() -> item { Problem(error ?: "Nothing here yet") { load(force = true) } }
                else -> itemsIndexed(list, key = { i, it -> "$i:${it.title}" }) { i, sh -> Appear(i) { Shelf(sh) } }
            }
            if (token != null && shelves?.isNotEmpty() == true) item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Pill(if (loadingMore) "Loading…" else "Show more", onClick = {
                        val t = token ?: return@Pill
                        if (loadingMore) return@Pill
                        loadingMore = true
                        scope.launch {
                            Feed.moreHome(t).fold(
                                onSuccess = { shelves = shelves.orEmpty() + it.shelves; token = it.continuation },
                                onFailure = { token = null },
                            )
                            loadingMore = false
                        }
                    })
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}


@Composable
private fun Hero(recent: List<Song>) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 34.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            var yours by remember { mutableStateOf(false) }
            val nm = displayName()
            Text(greeting() + if (nm.isBlank()) "," else ", $nm", style = MaterialTheme.typography.displayMedium, color = Ink.Text, modifier = Modifier.clickable { yours = true })
            if (yours) MakeItYoursDialog { yours = false }
            Text(
                if (recent.isEmpty()) "Pick something and the room fills with it." else "Pick up where you left off.",
                style = MaterialTheme.typography.titleLarge,
                color = Ink.Muted,
                modifier = Modifier.padding(top = 6.dp),
            )
            StatsChips()
        }
        if (recent.isNotEmpty()) {
            Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.take(6).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { song -> JumpBack(song, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun JumpBack(song: Song, modifier: Modifier) {
    Lift(modifier, onClick = { Player.play(song) }, amount = 1.02f) { hovered ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (hovered) Ink.Raised else Ink.Surface),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(song.thumbnailUrl, Modifier.size(52.dp), radius = 0.dp, px = 160)
            Text(
                song.title, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            if (hovered) Icon(Icons.Rounded.PlayArrow, null, tint = Ink.Ember, modifier = Modifier.padding(end = 10.dp).size(22.dp))
        }
    }
}

@Composable
fun Shelf(shelf: HomeShelf) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            SectionTitle(shelf.title, shelf.subtitle.takeIf { it.isNotBlank() }, Modifier.weight(1f))
            if (shelf.layout != ShelfLayout.LIST) {
                IconBtn(Icons.Rounded.ChevronLeft, "Back", { scope.launch { state.animateScrollBy(-700f) } }, size = 34.dp, tint = Ink.Muted)
                IconBtn(Icons.Rounded.ChevronRight, "Forward", { scope.launch { state.animateScrollBy(700f) } }, size = 34.dp, tint = Ink.Muted)
            }
        }
        if (shelf.layout == ShelfLayout.LIST) {
            val rows = shelf.items.take(12).chunked(4)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { column ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        column.forEach { QuickRow(it) }
                    }
                }
            }
        } else {
            LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                itemsIndexed(shelf.items, key = { i, it -> "$i:${it.videoId ?: it.browseId ?: it.title}" }) { _, it -> Card(it, wide = shelf.layout == ShelfLayout.VIDEO) }
            }
        }
    }
}

@Composable
private fun QuickRow(item: ShelfItem) {
    Lift(Modifier.fillMaxWidth(), onClick = { openItem(item) }, amount = 1.0f) { hovered ->
        WarmOnHover(hovered, item.videoId)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hovered) Ink.Text.copy(alpha = 0.07f) else Color.Transparent).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(item.thumbnailUrl, Modifier.size(46.dp), radius = 8.dp, px = 120)
            Column(Modifier.padding(start = 12.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun Card(item: ShelfItem, wide: Boolean = false, size: androidx.compose.ui.unit.Dp = 188.dp) {
    val width = if (wide) size * 1.7f else size
    val height = if (wide) size * 0.96f else size
    val artist = item.browseId?.startsWith("UC") == true
    Lift(Modifier.width(width), onClick = { openItem(item) }) { hovered ->
        WarmOnHover(hovered, item.videoId)
        Column {
            Box {
                Cover(item.thumbnailUrl, Modifier.width(width).height(height), radius = if (artist) 200.dp else 14.dp)
                val pop by androidx.compose.animation.core.animateFloatAsState(if (hovered && !artist) 1f else 0f, androidx.compose.animation.core.spring(0.5f, 420f), label = "pop")
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(10.dp).size(46.dp).graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop; translationY = (1f - pop) * 14f }
                        .shadow(14.dp, RoundedCornerShape(50), spotColor = Ink.Ember).clip(RoundedCornerShape(50)).background(Ink.Ember),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(27.dp)) }
            }
            Text(
                item.title, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
            )
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Loading() {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(Modifier.width(220.dp).height(26.dp).clip(RoundedCornerShape(8.dp)).background(Ink.Surface).shimmer())
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            repeat(6) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(188.dp).clip(RoundedCornerShape(14.dp)).background(Ink.Surface).shimmer())
                    Box(Modifier.width(140.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(Ink.Surface).shimmer())
                    Box(Modifier.width(90.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Ink.Surface).shimmer())
                }
            }
        }
    }
}

@Composable
fun Problem(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(message, style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
        Pill("Try again", retry, filled = true)
    }
}


/** The song you were last on, big, with its own cover blurred into the card. */
@Composable
private fun Featured(song: Song) {
    Lift(Modifier.fillMaxWidth().padding(bottom = 36.dp), onClick = { Player.play(song) }, amount = 1.01f) { hovered ->
        Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(26.dp)).background(Ink.Surface)) {
            Cover(song.thumbnailUrl, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.6f; scaleY = 1.6f; alpha = 0.55f }.androidxBlur(), radius = 0.dp, px = 300)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Ink.Bg.copy(alpha = 0.35f), 1f to Ink.Bg.copy(alpha = 0.92f))))
            Row(Modifier.fillMaxSize().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.thumbnailUrl, Modifier.size(146.dp).shadow(24.dp, RoundedCornerShape(18.dp)), radius = 18.dp, px = 600)
                Column(Modifier.weight(1f).padding(start = 26.dp)) {
                    Text("CONTINUE LISTENING", style = MaterialTheme.typography.labelSmall, color = Ink.Ember, letterSpacing = androidx.compose.ui.unit.TextUnit(3f, androidx.compose.ui.unit.TextUnitType.Sp))
                    Text(song.title, style = MaterialTheme.typography.headlineMedium, fontFamily = SerifFamily, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.titleMedium, color = Ink.Muted, maxLines = 1)
                }
                val sc by androidx.compose.animation.core.animateFloatAsState(if (hovered) 1.12f else 1f, androidx.compose.animation.core.spring(0.5f, 420f), label = "fp")
                Box(Modifier.size(64.dp).graphicsLayer { scaleX = sc; scaleY = sc }.shadow(18.dp, RoundedCornerShape(50), spotColor = Ink.Ember).clip(RoundedCornerShape(50)).background(Ink.Ember), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(38.dp))
                }
            }
        }
    }
}

private fun Modifier.androidxBlur() = this.then(Modifier.blur(28.dp))
