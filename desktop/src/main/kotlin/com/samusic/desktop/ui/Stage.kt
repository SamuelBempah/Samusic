package com.samusic.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.samusic.app.data.lyrics.LyricLine
import com.samusic.app.data.lyrics.LyricsRepository
import com.samusic.desktop.data.Library
import com.samusic.desktop.play.Backdrop
import com.samusic.desktop.play.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.sin

/** The cover's mood as a colour, so the whole stage tints itself to the song. */
@Composable
private fun rememberAmbient(url: String?): Color {
    var c by remember { mutableStateOf(Ink.Ember) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        val got = withContext(Dispatchers.IO) {
            runCatching {
                val img = ImageIO.read(URL(url)) ?: return@runCatching null
                var r = 0f; var g = 0f; var b = 0f; var w = 0f
                val step = maxOf(1, img.width / 40)
                for (y in 0 until img.height step step) for (x in 0 until img.width step step) {
                    val p = img.getRGB(x, y)
                    val pr = (p shr 16 and 255) / 255f; val pg = (p shr 8 and 255) / 255f; val pb = (p and 255) / 255f
                    val mx = maxOf(pr, pg, pb); val mn = minOf(pr, pg, pb)
                    val sat = mx - mn
                    val wt = sat * sat + 0.02f
                    r += pr * wt; g += pg * wt; b += pb * wt; w += wt
                }
                if (w == 0f) null else {
                    var cr = r / w; var cg = g / w; var cb = b / w
                    val mx = maxOf(cr, cg, cb).coerceAtLeast(0.01f)
                    val k = 0.82f / mx // lift to a vivid, usable brightness
                    Color((cr * k).coerceIn(0f, 1f), (cg * k).coerceIn(0f, 1f), (cb * k).coerceIn(0f, 1f))
                }
            }.getOrNull()
        }
        if (got != null) c = got
    }
    val shown by animateColorAsState(c, tween(900), label = "ambient")
    return shown
}

/** Full-window player: the canvas or video fills the room, the cover and controls float over an aurora tinted by the song. */
@Composable
fun Stage() {
    val song by Player.current.collectAsState()
    val frame by Backdrop.frame.collectAsState()
    val kind by Backdrop.kind.collectAsState()
    val playing by Player.playing.collectAsState()
    DisposableEffect(Unit) { Backdrop.setWanted(true); onDispose { Backdrop.setWanted(false) } }
    val s = song
    val ambient = rememberAmbient(s?.thumbnailUrl)
    val dur by Player.durationMs.collectAsState()
    var lines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    LaunchedEffect(s?.videoId) {
        lines = emptyList()
        val so = s ?: return@LaunchedEffect
        lines = runCatching { LyricsRepository.lyrics(so.videoId, so.title, so.artist, dur.coerceAtLeast(0L), so.albumName)?.lines }.getOrNull().orEmpty()
    }

    // entrance: the stage rises and settles
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 170f)) }

    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); translationY = (1f - enter.value) * 90f; scaleX = 0.96f + 0.04f * enter.value; scaleY = 0.96f + 0.04f * enter.value }
            .background(Ink.Bg).clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
    ) {
        // 1. the picture: canvas / video, or an aurora when there is none
        val f = frame
        if (f != null) {
            // Full-bleed: the picture fills the whole window, whatever its shape.
            Image(f, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.Center)
        }
        Aurora(ambient, strong = f == null, playing = playing)
        // 2. legibility
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Ink.Bg.copy(alpha = 0.50f), 0.40f to Ink.Bg.copy(alpha = 0.10f), 0.58f to Ink.Bg.copy(alpha = 0.30f), 1f to Ink.Bg.copy(alpha = 0.55f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Ink.Bg.copy(alpha = 0.85f))))

        Row(Modifier.fillMaxSize().padding(start = 64.dp, end = 56.dp, top = 56.dp, bottom = 44.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            // ---- left: cover, title, transport
            Column(Modifier.width(430.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                AnimatedContent(
                    s?.videoId, transitionSpec = { (fadeIn(tween(420)) + scaleIn(tween(520, easing = FastOutSlowInEasing), 0.9f)) togetherWith (fadeOut(tween(220)) + scaleOut(tween(260), 1.06f)) },
                    label = "cover",
                ) {
                    Box(Modifier.size(340.dp).drawBehind { drawCircle(Brush.radialGradient(listOf(ambient.copy(alpha = 0.55f), Color.Transparent), center, size.minDimension * 0.85f), size.minDimension * 0.85f) }) {
                        val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.02f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
                        Cover(s?.thumbnailUrl, Modifier.fillMaxSize().graphicsLayer { val k = if (playing) pulse else 1f; scaleX = k; scaleY = k }.shadow(36.dp, RoundedCornerShape(26.dp), ambientColor = ambient, spotColor = ambient), radius = 26.dp, px = 1200)
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text(s?.title ?: "", style = MaterialTheme.typography.headlineLarge, fontFamily = SerifFamily, color = Ink.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(s?.artist ?: "", style = MaterialTheme.typography.titleLarge, color = ambient.copy(alpha = 1f).lighten(), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                val why by Backdrop.status.collectAsState()
                if (kind == Backdrop.Kind.None && why.isNotBlank()) Text(why, style = MaterialTheme.typography.labelMedium, color = Ink.Muted, modifier = Modifier.padding(top = 8.dp))
                if (kind != Backdrop.Kind.None) Text(if (kind == Backdrop.Kind.Canvas) "CANVAS" else "MUSIC VIDEO", style = MaterialTheme.typography.labelSmall, color = Ink.Muted, modifier = Modifier.padding(top = 8.dp), letterSpacing = androidx.compose.ui.unit.TextUnit(3f, androidx.compose.ui.unit.TextUnitType.Sp))
                Spacer(Modifier.height(22.dp))
                Visualizer(ambient, playing)
                Spacer(Modifier.height(10.dp))
                StageSeek(ambient)
                Spacer(Modifier.height(14.dp))
                StageControls(ambient)
            }
            // ---- right: lyrics
            StageLyrics(lines, Modifier.weight(1f).fillMaxHeight(), ambient)
        }
        IconBtn(Icons.Rounded.KeyboardArrowDown, "Close", { Nav.stageOpen = false }, Modifier.align(Alignment.TopStart).padding(18.dp), size = 46.dp, background = Ink.Surface.copy(alpha = 0.6f))
    }
}

private fun Color.lighten() = Color(red + (1f - red) * 0.35f, green + (1f - green) * 0.35f, blue + (1f - blue) * 0.35f)

/** Two slow light blobs in the song's colour. */
@Composable
private fun Aurora(color: Color, strong: Boolean, playing: Boolean) {
    val t by rememberInfiniteTransition(label = "aurora").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "t")
    Canvas(Modifier.fillMaxSize()) {
        val a = if (strong) 0.5f else 0.22f
        val k = if (playing) 1f else 0.6f
        val c1 = Offset(size.width * (0.28f + 0.1f * sin(t)), size.height * (0.35f + 0.1f * sin(t * 1.3f)))
        val c2 = Offset(size.width * (0.78f + 0.08f * sin(t * 0.8f + 1f)), size.height * (0.7f + 0.1f * sin(t + 2f)))
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a * k), Color.Transparent), c1, size.minDimension * 0.9f), size.minDimension * 0.9f, c1)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a * 0.8f * k), Color.Transparent), c2, size.minDimension * 0.8f), size.minDimension * 0.8f, c2)
    }
}

/** Bars that move with the music's pulse (a rhythm cue; the real signal isn't available). */
@Composable
private fun Visualizer(color: Color, playing: Boolean) {
    val t by rememberInfiniteTransition(label = "viz").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "v")
    val level by animateFloatAsState(if (playing) 1f else 0.08f, tween(600), label = "lvl")
    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
        val n = 40
        val gap = 5f
        val w = (size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val v = (sin(t * 2f + i * 0.55f) * 0.5f + 0.5f) * (sin(t * 3f - i * 0.23f) * 0.5f + 0.5f)
            val h = (4f + v * (size.height - 4f)) * level + 3f
            drawRoundRect(color.copy(alpha = 0.35f + 0.55f * v), Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
private fun StageSeek(color: Color) {
    val pos by Player.positionMs.collectAsState()
    val dur by Player.durationMs.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val raw = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val frac by animateFloatAsState(raw, tween(170, easing = LinearEasing), label = "seek")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(fmtTime(((drag ?: frac) * dur).toLong()), style = MaterialTheme.typography.labelMedium, color = Ink.Muted, modifier = Modifier.width(46.dp))
        Thin(drag ?: frac, { drag = it }, Modifier.weight(1f), onCommit = { Player.seek((it * dur).toLong()); drag = null })
        Text("-" + fmtTime((dur - pos).coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = Ink.Muted, modifier = Modifier.width(52.dp), maxLines = 1)
    }
}

@Composable
private fun StageControls(color: Color) {
    val song by Player.current.collectAsState()
    val playing by Player.playing.collectAsState()
    val shuffle by Player.shuffle.collectAsState()
    val repeat by Player.repeat.collectAsState()
    val liked by Library.liked.songs.collectAsState()
    val s = song
    val isLiked = s != null && liked.any { it.videoId == s.videoId }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconBtn(Icons.Rounded.Shuffle, "Shuffle", { Player.toggleShuffle() }, size = 44.dp, tint = if (shuffle) color else Ink.Muted)
        IconBtn(Icons.Rounded.SkipPrevious, "Previous", { Player.previous() }, size = 56.dp)
        val (src, hov) = hoverState()
        val sc by animateFloatAsState(if (hov) 1.08f else 1f, spring(0.55f, 480f), label = "play")
        Box(
            Modifier.size(76.dp).graphicsLayer { scaleX = sc; scaleY = sc }.clip(CircleShape).background(Brush.linearGradient(listOf(color.lighten(), color)))
                .androidxHover(src).clickable(interactionSource = src, indication = null) { Player.toggle() },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(playing, transitionSpec = { (fadeIn(tween(160)) + scaleIn(spring(0.6f, 600f), 0.5f)) togetherWith fadeOut(tween(90)) }, label = "pp") { p ->
                Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color(0xFF140A04), modifier = Modifier.size(42.dp))
            }
        }
        IconBtn(Icons.Rounded.SkipNext, "Next", { Player.next() }, size = 56.dp)
        IconBtn(Icons.Rounded.Repeat, "Repeat", { Player.cycleRepeat() }, size = 44.dp, tint = if (repeat.name != "Off") color else Ink.Muted)
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        IconBtn(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like", { s?.let { toggleLike(it) } }, size = 44.dp, tint = if (isLiked) color else Ink.Muted)
        IconBtn(Icons.Rounded.QueueMusic, "Queue", { Nav.queueOpen = !Nav.queueOpen; Nav.stageOpen = false }, size = 44.dp, tint = Ink.Muted)
    }
}

private fun Modifier.androidxHover(src: MutableInteractionSource) = this.then(Modifier.hoverable(src))

@Composable
private fun StageLyrics(lines: List<LyricLine>, modifier: Modifier, color: Color) {
    val posState = Player.positionMs.collectAsState()
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("No synced lyrics for this one", style = MaterialTheme.typography.titleMedium, color = Ink.Muted) }
        return
    }
    // Only the line number is read here, so the list recomposes when the line changes, not on every position tick.
    val active by remember(lines) { androidx.compose.runtime.derivedStateOf { lines.indexOfLast { it.timeMs <= posState.value }.coerceAtLeast(0) } }
    val state = rememberLazyListState()
    // Scrolling by hand parks the auto-follow for a few seconds, and lifts the blur so the lines can be read.
    var lastUser by remember { mutableStateOf(0L) }
    var browsing by remember { mutableStateOf(false) }
    LaunchedEffect(lastUser) { if (lastUser != 0L) { browsing = true; kotlinx.coroutines.delay(4500); browsing = false } }
    LaunchedEffect(active, browsing) {
        if (browsing) return@LaunchedEffect
        val h = state.layoutInfo.viewportSize.height
        state.animateScrollToItem(active, scrollOffset = -(h / 3))
    }
    SmoothColumn(modifier.onWheel { lastUser = System.nanoTime() }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.85f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }, state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 260.dp, bottom = 400.dp)) {
        itemsIndexed(lines) { i, l ->
            if (l.isGap) { Spacer(Modifier.height(30.dp)); return@itemsIndexed }
            val d = abs(i - active)
            val blurTarget = if (d == 0 || browsing) 0f else (d * 1.3f).coerceAtMost(7f)
            val blurDp by animateFloatAsState(blurTarget, tween(420), label = "blur")
            val alpha by animateFloatAsState(if (d == 0) 1f else if (browsing) 0.85f else (0.62f - d * 0.1f).coerceAtLeast(0.2f), tween(420), label = "alpha")
            val sc by animateFloatAsState(if (d == 0) 1f else 0.9f, spring(0.8f, 260f), label = "sc")
            Text(
                l.text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = if (d == 0) Ink.Text else Ink.Text,
                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)
                    .graphicsLayer { this.alpha = alpha; scaleX = sc; scaleY = sc; transformOrigin = TransformOrigin(0f, 0.5f) }
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { Player.seek(l.timeMs) },
            )
        }
    }
}
