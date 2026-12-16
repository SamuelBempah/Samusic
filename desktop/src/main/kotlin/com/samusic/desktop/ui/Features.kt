package com.samusic.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.samusic.app.data.model.Song
import com.samusic.desktop.data.Playlists
import com.samusic.desktop.data.Sound
import com.samusic.desktop.data.Stash
import com.samusic.desktop.play.Player

/** The Offline Stash's own cover: an ember-to-plum gradient with rings rippling out from headphones. Drawn, so it needs no connection. */
@Composable
fun StashCover(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.linearGradient(0f to Color(0xFFFF9A4D), 0.5f to Color(0xFFE2562F), 1f to Color(0xFF3B1233), start = Offset(0f, 0f), end = Offset(size.width, size.height)))
            val c = Offset(size.width / 2f, size.height * 0.46f)
            for (i in 1..4) drawCircle(Color.White.copy(alpha = 0.20f - i * 0.04f), size.minDimension * (0.16f + i * 0.13f), c, style = Stroke(size.minDimension * 0.012f))
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), Offset(size.width * 0.2f, 0f), size.minDimension * 0.9f))
        }
        Icon(Icons.Rounded.Headphones, null, tint = Color.White, modifier = Modifier.fillMaxWidth(0.42f).aspectRatio(1f))
    }
}

@Composable
fun StashPage() {
    val songs by Stash.songs.collectAsState()
    val offline by Stash.offline.collectAsState()
    val liked by com.samusic.desktop.data.Library.liked.songs.collectAsState()
    val cur by Player.current.collectAsState()
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = 12.dp, bottom = 150.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 26.dp), verticalAlignment = Alignment.Bottom) {
                StashCover(Modifier.size(220.dp).clip(RoundedCornerShape(18.dp)))
                Column(Modifier.padding(start = 28.dp)) {
                    Text("PLAYLIST", style = MaterialTheme.typography.labelLarge, color = Ink.Ember)
                    Text("Offline Stash", style = MaterialTheme.typography.displaySmall, color = Ink.Text)
                    Text(if (offline) "No connection · plays from this PC" else "Saved on this PC as you listen · ${songs.size} songs", style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Play", { if (songs.isNotEmpty()) Player.playQueue(songs, 0) }, filled = true, icon = Icons.Rounded.PlayArrow)
                        Pill("Shuffle", { if (songs.isNotEmpty()) Player.playQueue(songs.shuffled(), 0) }, icon = Icons.Rounded.Shuffle)
                    }
                }
            }
        }
        if (songs.isEmpty()) item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { Text("Songs you play are kept here for offline listening.", style = MaterialTheme.typography.titleMedium, color = Ink.Muted) } }
        else item {
            Column(Modifier.fillMaxWidth()) {
                songs.forEachIndexed { i, s ->
                    Appear(i.coerceAtMost(10)) {
                        SongRow(s, i, cur?.videoId == s.videoId, liked.any { it.videoId == s.videoId }, { Player.playQueue(songs, i) }, { toggleLike(s) }, { Player.playNext(s) }, { Player.enqueue(s) })
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadsPage() {
    val songs by com.samusic.desktop.data.Downloads.songs.collectAsState()
    val busy by com.samusic.desktop.data.Downloads.active.collectAsState()
    val groups by com.samusic.desktop.data.Downloads.groups.collectAsState()
    val liked by com.samusic.desktop.data.Library.liked.songs.collectAsState()
    val cur by Player.current.collectAsState()
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = 12.dp, bottom = 150.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 26.dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.size(220.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Ink.Ember, Ink.EmberDeep))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Download, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(90.dp))
                }
                Column(Modifier.padding(start = 28.dp)) {
                    Text("PLAYLIST", style = MaterialTheme.typography.labelLarge, color = Ink.Ember)
                    Text("Downloads", style = MaterialTheme.typography.displaySmall, color = Ink.Text)
                    Text("${songs.size} songs" + if (busy.isNotEmpty()) " · ${busy.size} downloading" else "", style = MaterialTheme.typography.titleMedium, color = Ink.Muted)
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Play", { if (songs.isNotEmpty()) Player.playQueue(songs, 0) }, filled = true, icon = Icons.Rounded.PlayArrow)
                        Pill("Shuffle", { if (songs.isNotEmpty()) Player.playQueue(songs.shuffled(), 0) }, icon = Icons.Rounded.Shuffle)
                        Pill("Open folder", { runCatching { java.awt.Desktop.getDesktop().open(com.samusic.desktop.data.Downloads.root) } })
                    }
                }
            }
        }
        if (songs.isEmpty()) item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { Text("Right-click a song, or open a playlist or album, and choose Download.", style = MaterialTheme.typography.titleMedium, color = Ink.Muted) } }
        else groups.forEach { (folder, list) ->
            item(folder ?: "singles") {
                Column(Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(folder ?: "Songs", style = MaterialTheme.typography.titleLarge, color = Ink.Text, modifier = Modifier.weight(1f))
                        Text("${list.size} songs", style = MaterialTheme.typography.bodySmall, color = Ink.Muted, modifier = Modifier.padding(end = 12.dp))
                        Pill("Play", { Player.playQueue(list, 0) }, icon = Icons.Rounded.PlayArrow)
                    }
                    list.forEachIndexed { i, s ->
                        Appear(i.coerceAtMost(10)) {
                            SongRow(s, i, cur?.videoId == s.videoId, liked.any { it.videoId == s.videoId }, { Player.playQueue(list, i) }, { toggleLike(s) }, { Player.playNext(s) }, { Player.enqueue(s) })
                        }
                    }
                }
            }
        }
    }
}

/** On Home, where the connection is gone: the Stash as a playlist row. */
@Composable
fun OfflineStashCard() {
    val offline by Stash.offline.collectAsState()
    val songs by Stash.songs.collectAsState()
    val dl by com.samusic.desktop.data.Downloads.songs.collectAsState()
    if (offline && songs.isEmpty() && dl.isNotEmpty()) {
        Lift(Modifier.fillMaxWidth().padding(bottom = 28.dp), { Nav.go(Route.Downloads) }, amount = 1.01f) { hovered ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (hovered) Ink.Raised else Ink.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Ink.Ember, Ink.EmberDeep))), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Download, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(34.dp)) }
                Column(Modifier.padding(start = 16.dp)) {
                    Text("No internet connection", style = MaterialTheme.typography.labelMedium, color = Ink.Ember)
                    Text("Downloads", style = MaterialTheme.typography.titleLarge, color = Ink.Text)
                    Text("${dl.size} songs on this PC", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted)
                }
            }
        }
    }
    AnimatedVisibility(offline && songs.isNotEmpty(), enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut()) {
        Lift(Modifier.fillMaxWidth().padding(bottom = 28.dp), { Nav.go(Route.Stash) }, amount = 1.01f) { hovered ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (hovered) Ink.Raised else Ink.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                StashCover(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))
                Column(Modifier.padding(start = 16.dp)) {
                    Text("No internet connection", style = MaterialTheme.typography.labelMedium, color = Ink.Ember)
                    Text("Offline Stash", style = MaterialTheme.typography.titleLarge, color = Ink.Text)
                    Text("Playlist · ${songs.size} songs", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- equalizer

@Composable
fun EqualizerPage() {
    val bands by Sound.bands.collectAsState()
    val speed by Sound.speed.collectAsState()
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = 12.dp, bottom = 150.dp)) {
        item {
            Text("Equalizer", style = MaterialTheme.typography.displaySmall, color = Ink.Text)
            Text("Shape the sound, and the speed", style = MaterialTheme.typography.titleMedium, color = Ink.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 24.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Sound.presets.forEach { (name, g) -> Chip(name, g == bands) { Sound.preset(g) } }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 28.dp).clip(RoundedCornerShape(22.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(22.dp)).padding(24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                bands.forEachIndexed { i, v -> Band(Sound.labels[i], v) { Sound.setBand(i, it) } }
            }
            Text("PLAYBACK SPEED", style = MaterialTheme.typography.labelMedium, color = Ink.Ember, modifier = Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75, 1.0, 1.25, 1.5, 2.0).forEach { Chip(if (it == 1.0) "Normal" else "${it}×", speed == it) { Sound.setSpeed(it) } }
            }
        }
    }
}

@Composable
private fun Band(label: String, gain: Double, onChange: (Double) -> Unit) {
    var height by remember { mutableStateOf(1) }
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    fun at(y: Float) = ((1f - (y / height).coerceIn(0f, 1f)) * 24.0 - 12.0).let { Math.round(it * 2) / 2.0 }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%+.1f".format(gain), style = MaterialTheme.typography.labelSmall, color = Ink.Muted)
        Box(
            Modifier.padding(vertical = 10.dp).width(34.dp).height(220.dp).onSizeChanged { height = it.height.coerceAtLeast(1) }
                .pointerInput(Unit) { detectTapGestures { o -> change(at(o.y)) } }
                .pointerInput(Unit) { detectDragGestures { c, _ -> change(at(c.position.y)) } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.width(6.dp).fillMaxHeight().clip(CircleShape).background(Ink.Line))
            val frac = ((gain + 12.0) / 24.0).toFloat().coerceIn(0f, 1f)
            val anim by androidx.compose.animation.core.animateFloatAsState(frac, androidx.compose.animation.core.spring(0.8f, 500f), label = "band")
            Box(Modifier.width(6.dp).fillMaxHeight(anim).clip(CircleShape).background(Ink.Ember))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = (220.dp * anim - 9.dp).coerceAtLeast(0.dp)).size(18.dp).clip(CircleShape).background(Ink.Text))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ink.Muted)
    }
}

// ---------------------------------------------------------------- playlists

/** "Add to playlist": pick one of yours, or make a new one with this song in it. */
@Composable
fun PlaylistPicker() {
    val song = Nav.pickFor ?: return
    val mine by Playlists.mine.collectAsState()
    var name by remember { mutableStateOf("") }
    Dialog(onDismissRequest = { Nav.pickFor = null }) {
        Column(Modifier.popIn().width(440.dp).clip(RoundedCornerShape(24.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(24.dp)).padding(26.dp)) {
            Text("Add to playlist", style = MaterialTheme.typography.headlineSmall, color = Ink.Text)
            Text(song.title, style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, maxLines = 1, modifier = Modifier.padding(top = 2.dp, bottom = 16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ink.Raised).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (name.isEmpty()) Text("New playlist name", style = MaterialTheme.typography.titleSmall, color = Ink.Muted)
                    BasicTextField(name, { name = it.take(60) }, singleLine = true, textStyle = MaterialTheme.typography.titleSmall.copy(color = Ink.Text), cursorBrush = SolidColor(Ink.Ember), modifier = Modifier.fillMaxWidth())
                }
                IconBtn(Icons.Rounded.Add, "Create", { if (name.isNotBlank()) { Playlists.create(name, song); Nav.pickFor = null } }, size = 44.dp, tint = Ink.Ember)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().height(260.dp).let { it }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (mine.isEmpty()) Text("Sign in to add songs to your playlists.", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted)
                androidx.compose.foundation.lazy.LazyColumn {
                    items2(mine) { p ->
                        Lift(Modifier.fillMaxWidth(), { Playlists.add(p, song); Nav.pickFor = null }, amount = 1.01f) { h ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (h) Ink.Raised else Color.Transparent).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(p.thumbnailUrl, Modifier.size(42.dp), radius = 8.dp, px = 200)
                                Column(Modifier.padding(start = 12.dp)) {
                                    Text(p.title, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(p.subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Pill("Close", { Nav.pickFor = null }, Modifier.align(Alignment.End))
        }
    }
}

private fun <T> androidx.compose.foundation.lazy.LazyListScope.items2(list: List<T>, row: @Composable (T) -> Unit) =
    items(list.size) { row(list[it]) }

/** Short confirmations that slide in from the bottom. */
@Composable
fun NoticeToast(modifier: Modifier) {
    val msg by Playlists.notice.collectAsState()
    AnimatedVisibility(msg != null, modifier, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
        Text(msg.orEmpty(), style = MaterialTheme.typography.titleSmall, color = Ink.Text, modifier = Modifier.clip(RoundedCornerShape(50)).background(Ink.Raised).border(1.dp, Ink.Line, RoundedCornerShape(50)).padding(horizontal = 22.dp, vertical = 12.dp))
    }
}
