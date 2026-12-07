package com.samusic.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.samusic.app.data.lyrics.LyricLine
import com.samusic.app.data.lyrics.LyricsRepository
import com.samusic.desktop.AppInfo
import com.samusic.desktop.data.Library
import com.samusic.desktop.data.Settings
import com.samusic.desktop.play.Backdrop
import com.samusic.desktop.play.Player
import com.samusic.desktop.update.Updater

@Composable
fun App() {
    Box(Modifier.fillMaxSize().background(Ink.Bg).drawBehind {
        drawCircle(Brush.radialGradient(listOf(Ink.Ember.copy(alpha = 0.13f), Color.Transparent), Offset(size.width * 0.72f, -40f), size.width * 0.55f), size.width * 0.55f, Offset(size.width * 0.72f, -40f))
        drawCircle(Brush.radialGradient(listOf(Ink.EmberDeep.copy(alpha = 0.08f), Color.Transparent), Offset(0f, size.height), size.width * 0.4f), size.width * 0.4f, Offset(0f, size.height))
    }) {
        Row(Modifier.fillMaxSize()) {
            Sidebar()
            Column(Modifier.weight(1f).fillMaxHeight()) {
                TopBar()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    androidx.compose.animation.AnimatedContent(
                        Nav.current,
                        transitionSpec = {
                            (fadeIn(androidx.compose.animation.core.tween(280, 90)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(320)) { it / 24 }) togetherWith fadeOut(androidx.compose.animation.core.tween(120))
                        },
                        label = "page",
                    ) { r ->
                        when (r) {
                            is Route.Home -> HomePage()
                            is Route.Explore -> ExplorePage()
                            is Route.Settings -> SettingsPage()
                            is Route.Stash -> StashPage()
                            is Route.Equalizer -> EqualizerPage()
                            is Route.Mood -> MoodPage(r)
                            is Route.Search -> SearchPage(r.query)
                            is Route.Library -> LibraryPage(r.tab)
                            is Route.Detail -> DetailPage(r)
                        }
                    }
                    // fade the page into the dock
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Ink.Bg))))
                }
            }
            AnimatedVisibility(Nav.queueOpen, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) { QueuePanel() }
        }
        DockHudPill(Modifier.align(Alignment.BottomCenter).padding(start = 232.dp, end = if (Nav.queueOpen) 340.dp else 0.dp, bottom = 114.dp))
        Dock(Modifier.align(Alignment.BottomCenter).padding(start = 232.dp, end = if (Nav.queueOpen) 340.dp else 0.dp, bottom = 18.dp))
        AnimatedVisibility(Nav.stageOpen, enter = fadeIn(androidx.compose.animation.core.tween(260)), exit = fadeOut(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 8 }) { Stage() }
        TrackBanner(Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
        UpdateToast(Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 24.dp))
        NightTint()
        ProfileChooser()
        PlaylistPicker()
        NoticeToast(Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
        BreakReminder(Modifier.align(Alignment.BottomCenter).padding(bottom = 130.dp))
    }
}

@Composable
private fun Sidebar() {
    val cur = Nav.current
    val liked by Library.liked.songs.collectAsState()
    Column(
        Modifier.width(232.dp).fillMaxHeight().background(Brush.verticalGradient(listOf(Ink.Panel.copy(alpha = 0.92f), Ink.Bg.copy(alpha = 0.7f)))).padding(horizontal = 14.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.padding(start = 10.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Ink.Ember, Ink.EmberDeep))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.GraphicEq, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(20.dp))
            }
            Text("Samusic", style = MaterialTheme.typography.headlineSmall, fontFamily = SerifFamily, color = Ink.Text, modifier = Modifier.padding(start = 12.dp))
        }
        NavItem(Icons.Rounded.Home, "Home", cur is Route.Home) { Nav.go(Route.Home) }
        NavItem(Icons.Rounded.Search, "Search", cur is Route.Search) { Nav.go(Route.Search()) }
        NavItem(Icons.Rounded.Explore, "Explore", cur is Route.Explore || cur is Route.Mood) { Nav.go(Route.Explore) }
        NavItem(Icons.Rounded.LibraryMusic, "Library", cur is Route.Library) { Nav.go(Route.Library(0)) }
        Spacer(Modifier.height(18.dp))
        Text("YOURS", style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp), letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp))
        NavItem(Icons.Rounded.Headphones, "Offline Stash", cur is Route.Stash) { Nav.go(Route.Stash) }
        NavItem(Icons.Rounded.Equalizer, "Equalizer", cur is Route.Equalizer) { Nav.go(Route.Equalizer) }
        NavItem(Icons.Rounded.Favorite, "Liked · ${liked.size}", false) { Nav.go(Route.Library(0)) }
        NavItem(Icons.Rounded.History, "Recently played", false) { Nav.go(Route.Library(1)) }
        val mine by com.samusic.desktop.data.Playlists.mine.collectAsState()
        if (mine.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("PLAYLISTS", style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp), letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp))
            mine.take(5).forEach { p -> NavItem(Icons.Rounded.QueueMusic, p.title, false) { Nav.go(Route.Detail(p.browseId, p.title, p.subtitle, p.thumbnailUrl, com.samusic.app.data.model.BrowseType.PLAYLIST)) } }
        }
        Spacer(Modifier.weight(1f))
        AccountTile()
        NavItem(Icons.Rounded.Settings, "Settings", cur is Route.Settings) { Nav.go(Route.Settings) }
    }
}

@Composable
private fun NavItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val (source, hovered) = hoverState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(androidx.compose.animation.animateColorAsState(when { selected -> Ink.Ember.copy(alpha = 0.16f); hovered -> Ink.Text.copy(alpha = 0.06f); else -> Color.Transparent }, androidx.compose.animation.core.tween(220), label = "nav").value)
            .androidxHover(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) Ink.Ember else Ink.Muted, modifier = Modifier.size(21.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = if (selected) Ink.Text else Ink.Muted, modifier = Modifier.padding(start = 14.dp))
    }
}

private fun Modifier.androidxHover(source: androidx.compose.foundation.interaction.MutableInteractionSource) =
    this.then(Modifier.hoverable(source))

@Composable
private fun TopBar() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconBtn(Icons.Rounded.ChevronLeft, "Back", { Nav.back() }, tint = if (Nav.canGoBack) Ink.Text else Ink.Line, background = Ink.Surface)
        Spacer(Modifier.weight(1f))
        IconBtn(Icons.Rounded.QueueMusic, "Queue", { Nav.queueOpen = !Nav.queueOpen }, tint = if (Nav.queueOpen) Ink.Ember else Ink.Text, background = Ink.Surface)
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun Dock(modifier: Modifier) {
    val song by Player.current.collectAsState()
    val playing by Player.playing.collectAsState()
    val posS = Player.positionMs.collectAsState()
    val durS = Player.durationMs.collectAsState()
    val shuffle by Player.shuffle.collectAsState()
    val repeat by Player.repeat.collectAsState()
    val liked by Library.liked.songs.collectAsState()
    val loading by Player.loading.collectAsState()
    val vol by Settings.volume.collectAsState()
    val s = song
    var hover by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth(0.82f).height(84.dp).clip(RoundedCornerShape(26.dp))
            .background(Ink.Surface.copy(alpha = 0.94f)).border(1.dp, Brush.horizontalGradient(listOf(if (hover) Ink.Ember.copy(alpha = 0.5f) else Ink.Line, Ink.Ember.copy(alpha = if (playing || hover) 0.7f else 0.15f), if (hover) Ink.Ember.copy(alpha = 0.5f) else Ink.Line)), RoundedCornerShape(26.dp))
            // Hover gestures: wheel = volume, Shift+wheel = seek 5 s, middle click = play/pause.
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Enter) { hover = true }
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Exit) { hover = false }
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Scroll) { e ->
                val dy = e.changes.firstOrNull()?.scrollDelta?.let { if (it.y != 0f) it.y else it.x } ?: 0f
                if (dy != 0f) {
                    if (e.keyboardModifiers.isShiftPressed) {
                        val d = if (dy < 0) 5_000L else -5_000L
                        Player.seek(Player.positionMs.value + d)
                        DockHud.text = if (d > 0) "+5s" else "−5s"
                    } else {
                        val v = (Settings.volume.value + if (dy < 0) 0.05f else -0.05f).coerceIn(0f, 1f)
                        Player.setVolume(v)
                        DockHud.text = "Volume ${(v * 100).toInt()}%"
                    }
                    e.changes.forEach { it.consume() }
                }
            }
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press) { e ->
                if (e.buttons.isTertiaryPressed) { Player.toggle(); DockHud.text = if (playing) "Paused" else "Playing" }
            }
            .drawBehind { val f = if (durS.value > 0) (posS.value.toFloat() / durS.value).coerceIn(0f, 1f) else 0f; drawRect(Ink.Ember, Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width * f, 3f)) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clickable(enabled = s != null) { Nav.stageOpen = true }, verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.animation.AnimatedContent(s?.videoId, transitionSpec = { (fadeIn(androidx.compose.animation.core.tween(280)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(320), 0.85f)) togetherWith fadeOut(androidx.compose.animation.core.tween(120)) }, label = "dockcover") {
                Cover(s?.thumbnailUrl, Modifier.size(54.dp), radius = 12.dp)
            }
            Column(Modifier.padding(horizontal = 14.dp).weight(1f, fill = false)) {
                androidx.compose.animation.AnimatedContent(s?.title ?: "Nothing playing", transitionSpec = { (fadeIn(androidx.compose.animation.core.tween(260)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(300)) { it / 2 }) togetherWith (fadeOut(androidx.compose.animation.core.tween(120)) + androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(200)) { -it / 2 }) }, label = "docktitle") { t ->
                    Text(t, style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(Player.message.collectAsState().value ?: s?.artist ?: "Pick a song", style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (s != null) {
                val on = liked.any { it.videoId == s.videoId }
                val pop by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0.999f, androidx.compose.animation.core.spring(0.35f, 500f), label = "heart")
                IconBtn(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like", { toggleLike(s) }, Modifier.graphicsLayer { scaleX = pop; scaleY = pop }, size = 36.dp, tint = if (on) Ink.Ember else Ink.Muted)
            }
        }
        Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconBtn(Icons.Rounded.Shuffle, "Shuffle", { Player.toggleShuffle() }, size = 36.dp, tint = if (shuffle) Ink.Ember else Ink.Muted)
                IconBtn(Icons.Rounded.SkipPrevious, "Previous", { Player.previous() }, size = 40.dp)
                Box(Modifier.size(48.dp).clip(CircleShape).background(Ink.Ember).clickable { Player.toggle() }, contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(28.dp))
                }
                IconBtn(Icons.Rounded.SkipNext, "Next", { Player.next() }, size = 40.dp)
                IconBtn(Icons.Rounded.Repeat, "Repeat", { Player.cycleRepeat() }, size = 36.dp, tint = if (repeat.name != "Off") Ink.Ember else Ink.Muted)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmtTime(posS.value), style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.width(42.dp))
                Seek(Modifier.weight(1f))
                Text(if (loading) "…" else fmtTime(durS.value), style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.width(42.dp))
            }
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            Icon(if (vol <= 0.01f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
            Thin(vol, { Player.setVolume(it); Settings.setVolume(it) }, Modifier.width(110.dp).padding(horizontal = 8.dp))
            SleepButton()
            IconBtn(Icons.Rounded.OpenInFull, "Stage", { if (s != null) Nav.stageOpen = true }, size = 38.dp, tint = Ink.Ember)
        }
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(thumbColor = Ink.Ember, activeTrackColor = Ink.Ember, inactiveTrackColor = Ink.Line)

@Composable
private fun Seek(modifier: Modifier) {
    val pos by Player.positionMs.collectAsState()
    val dur by Player.durationMs.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val raw = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val frac by androidx.compose.animation.core.animateFloatAsState(raw, androidx.compose.animation.core.tween(170, easing = androidx.compose.animation.core.LinearEasing), label = "seek")
    Thin(drag ?: frac, { drag = it }, modifier.padding(horizontal = 6.dp), onCommit = { Player.seek((it * dur).toLong()); drag = null })
}

@Composable
private fun QueuePanel() {
    val q by Player.queue.collectAsState()
    val idx by Player.index.collectAsState()
    val state = rememberLazyListState()
    LaunchedEffect(idx) { if (idx in q.indices) state.animateScrollToItem(idx) }
    Column(Modifier.width(340.dp).fillMaxHeight().background(Ink.Panel).padding(top = 14.dp, bottom = 120.dp)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Up next", style = MaterialTheme.typography.titleLarge, color = Ink.Text, modifier = Modifier.weight(1f))
            Pill("Clear", { Player.clearQueue() })
        }
        LazyColumn(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
            itemsIndexed(q, key = { i, s -> "$i${s.videoId}" }) { i, s ->
                val here = i == idx
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (here) Ink.Ember.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { Player.playIndex(i) }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(s.thumbnailUrl, Modifier.size(42.dp), radius = 8.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.title, style = MaterialTheme.typography.titleSmall, color = if (here) Ink.Ember else Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!here) IconBtn(Icons.Rounded.Close, "Remove", { Player.removeAt(i) }, size = 30.dp, tint = Ink.Muted)
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog() {
    val video by Settings.videoBackdrop.collectAsState()
    val canvas by Settings.animatedCanvas.collectAsState()
    val auto by Settings.autoplay.collectAsState()
    val upd by Settings.checkUpdates.collectAsState()
    val st by Updater.state.collectAsState()
    Dialog(onDismissRequest = { Nav.settingsOpen = false }) {
        Column(Modifier.width(460.dp).clip(RoundedCornerShape(22.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(22.dp)).padding(26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, color = Ink.Text)
            Toggle("Video backdrop", "Play the music video behind the stage", video) { Settings.set(Settings.videoBackdrop, "videoBackdrop", it) }
            Toggle("Animated canvas", "Use looping canvas art when a song has one", canvas) { Settings.set(Settings.animatedCanvas, "animatedCanvas", it) }
            Toggle("Autoplay", "Keep playing similar songs when the queue ends", auto) { Settings.set(Settings.autoplay, "autoplay", it) }
            Toggle("Check for updates", "Look for a new Samusic on launch", upd) { Settings.set(Settings.checkUpdates, "checkUpdates", it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Samusic ${AppInfo.VERSION}", style = MaterialTheme.typography.titleSmall, color = Ink.Text)
                    Text(Updater.describe(st), style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                }
                Pill("Check now", { Updater.check(force = true) })
            }
            var yours by remember { mutableStateOf(false) }
            Pill("Name & accent colour", { yours = true })
            if (yours) MakeItYoursDialog { yours = false }
            Pill("Done", { Nav.settingsOpen = false }, Modifier.align(Alignment.End), filled = true)
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink.Text)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
        }
        Switch(on, change, colors = SwitchDefaults.colors(checkedTrackColor = Ink.Ember, checkedThumbColor = Color(0xFF1A0B02)))
    }
}

@Composable
private fun UpdateToast(modifier: Modifier) {
    val st by Updater.state.collectAsState()
    val avail = st as? Updater.State.Available
    val busy = st as? Updater.State.Working
    AnimatedVisibility(avail != null || busy != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.Raised).border(1.dp, Ink.Ember.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text(if (avail != null) "Samusic ${avail.version} is ready" else "Updating…", style = MaterialTheme.typography.titleSmall, color = Ink.Text)
                Text(avail?.notes?.lineSequence()?.firstOrNull().orEmpty().ifBlank { busy?.what ?: "" }, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1)
            }
            if (avail != null) { Pill("Later", { Updater.dismiss() }); Pill("Update", { Updater.install(avail) }, filled = true) }
        }
    }
}

/** A thin ember track that thickens under the pointer. Taps and drags both report the new fraction; [onCommit] fires on release. */
@Composable
fun Thin(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, onCommit: (Float) -> Unit = {}) {
    val (source, hovered) = hoverState()
    var width by remember { mutableStateOf(1) }
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val commit by androidx.compose.runtime.rememberUpdatedState(onCommit)
    var last by remember { mutableStateOf(0f) }
    val h by androidx.compose.animation.core.animateDpAsState(if (hovered) 8.dp else 4.dp, androidx.compose.animation.core.tween(140))
    Box(
        modifier.height(26.dp).hoverable(source).onSizeChangedPx { width = it.coerceAtLeast(1) }
            .pointerInput(Unit) { detectTapGestures { val f = (it.x / width).coerceIn(0f, 1f); last = f; change(f); commit(f) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o -> val f = (o.x / width).coerceIn(0f, 1f); last = f; change(f) },
                    onDragEnd = { commit(last) }, onDragCancel = { commit(last) },
                ) { c, _ -> val f = (c.position.x / width).coerceIn(0f, 1f); last = f; change(f) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(h).clip(CircleShape).background(Ink.Line))
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(h).clip(CircleShape).background(if (hovered) Ink.Ember else Ink.Cream))
    }
}

private fun Modifier.onSizeChangedPx(f: (Int) -> Unit) = this.then(Modifier.onSizeChanged { f(it.width) })

@Composable
private fun AccountTile() {
    val signedIn by com.samusic.desktop.auth.Account.signedIn.collectAsState()
    val profile by com.samusic.desktop.auth.Account.profile.collectAsState()
    val busy by com.samusic.desktop.auth.Account.busy.collectAsState()
    val msg by com.samusic.desktop.auth.Account.message.collectAsState()
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(Ink.Surface).padding(12.dp)) {
        if (signedIn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(profile?.thumbnailUrl, Modifier.size(38.dp), radius = 50.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(profile?.name ?: "Signed in", style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("YouTube Music", style = MaterialTheme.typography.labelSmall, color = Ink.Mint)
                }
                IconBtn(Icons.Rounded.SwitchAccount, "Switch profile", { com.samusic.desktop.auth.Account.openChooser(force = true) }, size = 32.dp, tint = Ink.Muted)
                IconBtn(Icons.Rounded.Logout, "Sign out", { com.samusic.desktop.auth.Account.signOut() }, size = 32.dp, tint = Ink.Muted)
            }
        } else {
            Text("Sign in for your library, likes and mixes", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
            Spacer(Modifier.height(10.dp))
            Pill(if (busy) "Waiting…" else "Sign in", { com.samusic.desktop.auth.Account.signIn() }, Modifier.fillMaxWidth(), filled = true, icon = Icons.Rounded.AccountCircle)
            msg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Ink.Cream, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
}

@Composable
private fun SleepButton() {
    var mins by remember { mutableStateOf(0) }
    LaunchedEffect(mins) {
        if (mins > 0) { kotlinx.coroutines.delay(mins * 60_000L); if (Player.playing.value) Player.toggle(); mins = 0 }
    }
    Box {
        IconBtn(Icons.Rounded.Bedtime, if (mins == 0) "Sleep timer" else "Sleep in $mins min", { mins = when (mins) { 0 -> 15; 15 -> 30; 30 -> 60; else -> 0 } }, size = 38.dp, tint = if (mins > 0) Ink.Mint else Ink.Muted)
        if (mins > 0) Text("$mins", style = MaterialTheme.typography.labelSmall, color = Ink.Mint, modifier = Modifier.align(Alignment.BottomEnd))
    }
}


/** The small readout that floats over the dock when a hover gesture changes something. */
object DockHud { var text by mutableStateOf<String?>(null) }

@Composable
private fun DockHudPill(modifier: Modifier) {
    val t = DockHud.text
    LaunchedEffect(t) { if (t != null) { kotlinx.coroutines.delay(1100); if (DockHud.text == t) DockHud.text = null } }
    androidx.compose.animation.AnimatedVisibility(t != null, modifier, enter = fadeIn(androidx.compose.animation.core.tween(120)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(160), 0.9f), exit = fadeOut(androidx.compose.animation.core.tween(260))) {
        var last by remember { mutableStateOf("") }
        if (t != null) last = t
        Text(last, color = Ink.Text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(50)).background(Ink.Surface.copy(alpha = 0.96f)).border(1.dp, Ink.Ember.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp))
    }
}
