package com.samusic.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Flag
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.samusic.app.data.model.BrowseType
import com.samusic.app.data.model.Song
import com.samusic.desktop.data.Accent
import com.samusic.desktop.data.Prefs
import com.samusic.desktop.data.Stats
import com.samusic.desktop.play.Player
import kotlinx.coroutines.delay
import java.time.LocalDate

fun displayName(): String = Prefs.str("name", "").ifBlank { System.getProperty("user.name") ?: "" }.replaceFirstChar { it.uppercase() }

@Composable
fun StatsChips() {
    val s by Stats.snapshot.collectAsState()
    val goal by Stats.goalMinutes.collectAsState()
    var heat by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 14.dp)) {
        StatChip(Icons.Rounded.LocalFireDepartment, "${s.streak}-day streak", s.streak > 0) { heat = true }
        StatChip(Icons.Rounded.Flag, "${s.todayMinutes} / $goal min today", s.todayMinutes >= goal) { heat = true }
    }
    if (heat) HeatmapDialog(s) { heat = false }
}

@Composable
private fun StatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, on: Boolean, click: () -> Unit) {
    val (source, hovered) = hoverState()
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) Ink.Ember.copy(alpha = 0.18f) else Ink.Surface).border(1.dp, if (on) Ink.Ember.copy(alpha = 0.5f) else Ink.Line, RoundedCornerShape(50))
            .hoverable(source).clickable(interactionSource = source, indication = null, onClick = click).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (on) Ink.Ember else Ink.Muted, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = Ink.Text, modifier = Modifier.padding(start = 8.dp))
    }
}


@Composable
fun HeatmapDialog(s: Stats.Snapshot, close: () -> Unit) {
    val goal by Stats.goalMinutes.collectAsState()
    Dialog(onDismissRequest = close) {
        Column(Modifier.popIn().width(560.dp).clip(RoundedCornerShape(22.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(22.dp)).padding(26.dp)) {
            Text("Your listening", style = MaterialTheme.typography.headlineSmall, color = Ink.Text)
            Text("${s.streak}-day streak · longest ${s.longest} · ${s.todayMinutes} min today", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
            val today = LocalDate.now()
            val start = today.minusDays(((today.dayOfWeek.value % 7) + 7 * 16).toLong())
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (w in 0 until 17) Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (d in 0 until 7) {
                        val day = start.plusDays((w * 7 + d).toLong())
                        val sec = if (day.isAfter(today)) -1 else (s.days[day.toEpochDay()] ?: 0)
                        val a = if (sec < 0) 0f else if (sec == 0) 0.07f else (0.25f + 0.75f * (sec / (goal * 60f)).coerceAtMost(1f))
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(if (sec < 0) Color.Transparent else if (sec == 0) Ink.Text.copy(alpha = a) else Ink.Ember.copy(alpha = a)))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("Daily goal", style = MaterialTheme.typography.labelMedium, color = Ink.Muted)
            Row(Modifier.padding(top = 8.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120).forEach { Chip("$it min", it == goal) { Stats.setGoal(it) } }
            }
            Pill("Done", close, Modifier.align(Alignment.End), filled = true)
        }
    }
}

@Composable
fun MakeItYoursDialog(close: () -> Unit) {
    var name by remember { mutableStateOf(Prefs.str("name", "")) }
    var accent by remember { mutableStateOf(Prefs.int("accent", 0)) }
    Dialog(onDismissRequest = close) {
        Column(Modifier.popIn().width(440.dp).clip(RoundedCornerShape(22.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(22.dp)).padding(26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Make it yours", style = MaterialTheme.typography.headlineSmall, color = Ink.Text)
            Text("Your name", style = MaterialTheme.typography.labelMedium, color = Ink.Muted)
            BasicTextField(
                name, { name = it.take(24); Prefs.setStr("name", name) }, singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink.Text), cursorBrush = SolidColor(Ink.Ember),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ink.Raised).padding(14.dp),
            )
            Text("Accent", style = MaterialTheme.typography.labelMedium, color = Ink.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Accent.entries.forEachIndexed { i, a ->
                    val sc by androidx.compose.animation.core.animateFloatAsState(if (i == accent) 1.14f else 1f, androidx.compose.animation.core.spring(0.5f, 500f), label = "sw")
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(46.dp).scale(sc).clip(CircleShape).background(Color(a.color)).border(if (i == accent) 3.dp else 0.dp, Ink.Text, CircleShape)
                                .clickable { accent = i; Prefs.setInt("accent", i); Ink.Ember = Color(a.color) },
                        )
                        Text(a.label, style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Pill("Done", close, Modifier.align(Alignment.End), filled = true)
        }
    }
}


/** A banner that slides in when the song changes, like the phone's. */
@Composable
fun TrackBanner(modifier: Modifier) {
    val song by Player.current.collectAsState()
    var shown by remember { mutableStateOf<Song?>(null) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(song?.videoId) {
        if (first) { first = false; return@LaunchedEffect }
        shown = song
        delay(3200)
        shown = null
    }
    val on by com.samusic.desktop.data.Settings.trackBanner.collectAsState()
    AnimatedVisibility(on && shown != null && !Nav.stageOpen, modifier, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        val s = shown
        Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Ink.Raised).border(1.dp, Ink.Line, RoundedCornerShape(18.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s?.thumbnailUrl, Modifier.size(44.dp), radius = 10.dp, px = 120)
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text("Now playing", style = MaterialTheme.typography.labelSmall, color = Ink.Ember)
                Text(s?.title.orEmpty(), style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1)
                Text(s?.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1)
            }
        }
    }
}

/** Right-click menu for a song, like the phone's long-press actions. */
@Composable
fun SongMenu(song: Song, content: @Composable () -> Unit) {
    ContextMenuArea(items = {
        buildList {
            add(ContextMenuItem("Start radio") { Player.play(song) })
            add(ContextMenuItem("Play next") { Player.playNext(song) })
            add(ContextMenuItem("Add to queue") { Player.enqueue(song) })
            add(ContextMenuItem(if (com.samusic.desktop.data.Library.liked.contains(song.videoId)) "Remove from liked" else "Like") { toggleLike(song) })
            add(ContextMenuItem("Add to playlist…") { Nav.pickFor = song })
            add(
                if (com.samusic.desktop.data.Downloads.has(song.videoId)) ContextMenuItem("Remove download") { com.samusic.desktop.data.Downloads.delete(song.videoId) }
                else ContextMenuItem("Download") { com.samusic.desktop.data.Downloads.download(song); com.samusic.desktop.data.Playlists.say("Downloading “${song.title}”") },
            )
            add(ContextMenuItem("Copy link") { runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection("https://music.youtube.com/watch?v=${song.videoId}"), null) } })
            song.artistId?.let { id -> add(ContextMenuItem("Go to artist") { Nav.go(Route.Detail(id, song.artist, "", null, BrowseType.ARTIST)) }) }
            song.albumId?.let { id -> add(ContextMenuItem("Go to album") { Nav.go(Route.Detail(id, song.albumName.orEmpty(), song.artist, song.thumbnailUrl, BrowseType.ALBUM)) }) }
        }
    }, content = content)
}


/** "Which profile should Samusic use?" — your own channel or any brand channel on the login. */
@Composable
fun ProfileChooser() {
    val open by com.samusic.desktop.auth.Account.choosing.collectAsState()
    if (!open) return
    val list by com.samusic.desktop.auth.Account.channels.collectAsState()
    val active by com.samusic.desktop.auth.Account.activeKey.collectAsState()
    Dialog(onDismissRequest = { com.samusic.desktop.auth.Account.choosing.value = false }) {
        Column(Modifier.popIn().width(480.dp).clip(RoundedCornerShape(24.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(24.dp)).padding(26.dp)) {
            Text("Choose a profile", style = MaterialTheme.typography.headlineSmall, color = Ink.Text)
            Text("Samusic will use this profile's library, likes and mixes on this PC.", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
            list.forEach { c ->
                val here = c.key == active || (active == null && c.activeOnWeb)
                Lift(Modifier.fillMaxWidth().padding(bottom = 8.dp), { com.samusic.desktop.auth.Account.choose(c) }, amount = 1.015f) { hovered ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (here) Ink.Ember.copy(alpha = 0.16f) else if (hovered) Ink.Raised else Ink.Panel)
                            .border(1.dp, if (here) Ink.Ember else Ink.Line, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(c.thumbnailUrl, Modifier.size(48.dp), radius = 50.dp, px = 200)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(c.name, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1)
                            Text(c.subtitle.ifBlank { if (c.pageId != null) "Brand channel" else "Personal" }, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1)
                        }
                        if (here) Text("In use", style = MaterialTheme.typography.labelMedium, color = Ink.Ember)
                    }
                }
            }
            Pill("Cancel", { com.samusic.desktop.auth.Account.choosing.value = false }, Modifier.align(Alignment.End))
        }
    }
}
