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
import androidx.compose.ui.input.pointer.pointerInput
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
    Box(Modifier.fillMaxSize().background(Ink.Bg)) {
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
        Dock(Modifier.align(Alignment.BottomCenter).padding(start = 232.dp, end = if (Nav.queueOpen) 340.dp else 0.dp, bottom = 18.dp))
        AnimatedVisibility(Nav.stageOpen, enter = fadeIn(), exit = fadeOut()) { Stage() }
        TrackBanner(Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
        UpdateToast(Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 24.dp))
        if (Nav.settingsOpen) SettingsDialog()
    }
}

@Composable
private fun Sidebar() {
    val cur = Nav.current
    val liked by Library.liked.songs.collectAsState()
    Column(
        Modifier.width(232.dp).fillMaxHeight().background(Ink.Panel).padding(horizontal = 14.dp, vertical = 22.dp),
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
        NavItem(Icons.Rounded.Favorite, "Liked · ${liked.size}", false) { Nav.go(Route.Library(0)) }
        NavItem(Icons.Rounded.History, "Recently played", false) { Nav.go(Route.Library(1)) }
        Spacer(Modifier.weight(1f))
        AccountTile()
        NavItem(Icons.Rounded.Settings, "Settings", false) { Nav.settingsOpen = true }
    }
}

@Composable
private fun NavItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val (source, hovered) = hoverState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(when { selected -> Ink.Ember.copy(alpha = 0.16f); hovered -> Ink.Text.copy(alpha = 0.06f); else -> Color.Transparent })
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

@Composable
private fun Dock(modifier: Modifier) {
    val song by Player.current.collectAsState()
    val playing by Player.playing.collectAsState()
    val pos by Player.positionMs.collectAsState()
    val dur by Player.durationMs.collectAsState()
    val shuffle by Player.shuffle.collectAsState()
    val repeat by Player.repeat.collectAsState()
    val liked by Library.liked.songs.collectAsState()
    val loading by Player.loading.collectAsState()
    val vol by Settings.volume.collectAsState()
    val s = song
    Row(
        modifier.fillMaxWidth(0.82f).height(84.dp).clip(RoundedCornerShape(26.dp))
            .background(Ink.Surface.copy(alpha = 0.94f)).border(1.dp, Ink.Line, RoundedCornerShape(26.dp)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clickable(enabled = s != null) { Nav.stageOpen = true }, verticalAlignment = Alignment.CenterVertically) {
            Cover(s?.thumbnailUrl, Modifier.size(54.dp), radius = 12.dp)
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text(s?.title ?: "Nothing playing", style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Player.message.collectAsState().value ?: s?.artist ?: "Pick a song", style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (s != null) IconBtn(if (liked.any { it.videoId == s.videoId }) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like", { toggleLike(s) }, size = 36.dp, tint = if (liked.any { it.videoId == s.videoId }) Ink.Ember else Ink.Muted)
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
                Text(fmtTime(pos), style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.width(42.dp))
                Seek(pos, dur, Modifier.weight(1f))
                Text(if (loading) "…" else fmtTime(dur), style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.width(42.dp))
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
private fun Seek(pos: Long, dur: Long, modifier: Modifier) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Thin(drag ?: frac, { drag = it }, modifier.padding(horizontal = 6.dp), onDone = { drag?.let { Player.seek((it * dur).toLong()) }; drag = null })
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

/** Full-window "Stage": the canvas or video fills the room, dissolving into the lyrics. */
@Composable
private fun Stage() {
    val song by Player.current.collectAsState()
    val frame by Backdrop.frame.collectAsState()
    val kind by Backdrop.kind.collectAsState()
    val pos by Player.positionMs.collectAsState()
    val dur by Player.durationMs.collectAsState()
    val playing by Player.playing.collectAsState()
    DisposableEffect(Unit) { Backdrop.setWanted(true); onDispose { Backdrop.setWanted(false) } }
    var lines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    LaunchedEffect(song?.videoId) {
        lines = emptyList()
        val s = song ?: return@LaunchedEffect
        lines = runCatching { LyricsRepository.lyrics(s.videoId, s.title, s.artist, dur.coerceAtLeast(0L), s.albumName)?.lines }.getOrNull().orEmpty()
    }
    val s = song
    Box(Modifier.fillMaxSize().background(Ink.Bg).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}) {
        val f = frame
        if (f != null) {
            Image(
                f, null, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.55f to Color.Black, 1f to Color.Black), blendMode = BlendMode.DstIn) },
                contentScale = ContentScale.Crop, alignment = Alignment.CenterStart,
            )
        } else if (s != null) {
            Cover(s.thumbnailUrl, Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f }, radius = 0.dp)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Ink.Bg.copy(alpha = 0.55f), 1f to Ink.Bg.copy(alpha = 0.92f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Ink.Bg)))

        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                if (kind == Backdrop.Kind.None) {
                    val br by androidx.compose.animation.core.rememberInfiniteTransition(label = "br").animateFloat(1f, 1.035f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2600), androidx.compose.animation.core.RepeatMode.Reverse), label = "br")
                    Cover(s?.thumbnailUrl, Modifier.size(260.dp).graphicsLayer { scaleX = br; scaleY = br }, radius = 22.dp)
                }
                Spacer(Modifier.height(22.dp))
                Text(s?.title ?: "", style = MaterialTheme.typography.displaySmall, color = Ink.Text, maxLines = 2)
                Text(s?.artist ?: "", style = MaterialTheme.typography.titleLarge, color = Ink.Cream)
                Spacer(Modifier.height(10.dp))
                Text(when (kind) { Backdrop.Kind.Canvas -> "Canvas"; Backdrop.Kind.Video -> "Video"; else -> "" }, style = MaterialTheme.typography.labelMedium, color = Ink.Ember)
                Spacer(Modifier.height(90.dp))
            }
            Lyrics(lines, pos, Modifier.weight(1f).fillMaxHeight().padding(bottom = 100.dp))
        }
        IconBtn(Icons.Rounded.KeyboardArrowDown, "Close", { Nav.stageOpen = false }, Modifier.align(Alignment.TopStart).padding(18.dp), size = 46.dp, background = Ink.Surface.copy(alpha = 0.7f))
    }
}

@Composable
private fun Lyrics(lines: List<LyricLine>, pos: Long, modifier: Modifier) {
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("No synced lyrics", style = MaterialTheme.typography.titleMedium, color = Ink.Muted) }
        return
    }
    val active = lines.indexOfLast { it.timeMs <= pos }.coerceAtLeast(0)
    val state = rememberLazyListState()
    LaunchedEffect(active) { state.animateScrollToItem((active - 3).coerceAtLeast(0)) }
    LazyColumn(state = state, modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(lines) { i, l ->
            if (l.isGap) Spacer(Modifier.height(20.dp)) else {
                val col by androidx.compose.animation.animateColorAsState(
                    when { i == active -> Ink.Text; i < active -> Ink.Muted.copy(alpha = 0.45f); else -> Ink.Muted.copy(alpha = 0.7f) },
                    androidx.compose.animation.core.tween(350), label = "lyric",
                )
                val sc by androidx.compose.animation.core.animateFloatAsState(if (i == active) 1.06f else 1f, androidx.compose.animation.core.spring(stiffness = 220f), label = "lsc")
                Text(
                    l.text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = col,
                    modifier = Modifier.graphicsLayer { scaleX = sc; scaleY = sc; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }.clickable { Player.seek(l.timeMs) },
                )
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

/** A thin ember track that thickens under the pointer. */
@Composable
fun Thin(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    val (source, hovered) = hoverState()
    var width by remember { mutableStateOf(1) }
    val h by androidx.compose.animation.core.animateDpAsState(if (hovered) 8.dp else 4.dp)
    Box(
        modifier.height(22.dp).hoverable(source).onSizeChangedPx { width = it.coerceAtLeast(1) }
            .pointerInput(Unit) { detectTapGestures { onChange((it.x / width).coerceIn(0f, 1f)); onDone() } }
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = onDone, onDragCancel = onDone) { c, _ -> onChange((c.position.x / width).coerceIn(0f, 1f)) }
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
