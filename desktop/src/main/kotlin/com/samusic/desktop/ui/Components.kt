package com.samusic.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.crossfade
import com.samusic.app.data.model.Song

/** A cover, with the app's own placeholder behind it so a slow image never leaves a hole. */
@Composable
fun Cover(url: String?, modifier: Modifier = Modifier, radius: Dp = 12.dp, crop: ContentScale = ContentScale.Crop, px: Int = 360) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier.clip(shape).background(
            Brush.linearGradient(listOf(Ink.Raised, Ink.Surface), Offset.Zero, Offset(400f, 400f)),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = Ink.Line, modifier = Modifier.fillMaxSize(0.35f))
        if (!url.isNullOrBlank()) {
            val ctx = coil3.compose.LocalPlatformContext.current
            val request = remember(url, px) { coil3.request.ImageRequest.Builder(ctx).data(sharp(url, px)).crossfade(120).build() }
            AsyncImage(
                model = request,
                contentDescription = null, contentScale = crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** True while the pointer is over the element it is attached to. */
@Composable
fun hoverState(): Pair<MutableInteractionSource, Boolean> {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    return source to hovered
}

/** Looks the song's audio up once the pointer has rested on it for a moment, so a click starts it at once. */
@Composable
fun WarmOnHover(hovered: Boolean, videoId: String?) {
    LaunchedEffect(hovered, videoId) {
        if (hovered && videoId != null) { kotlinx.coroutines.delay(150); com.samusic.desktop.play.Player.warm(videoId) }
    }
}

/** A clickable surface that lifts a little under the pointer. */
@Composable
fun Lift(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    amount: Float = 1.03f,
    content: @Composable BoxScope.(hovered: Boolean) -> Unit,
) {
    val (source, hovered) = hoverState()
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else if (hovered) amount else 1f, androidx.compose.animation.core.tween(110), label = "lift")
    Box(
        modifier
            .scale(s)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) { content(hovered) }
}

@Composable
fun IconBtn(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = Ink.Text,
    background: Color = Color.Transparent,
) {
    val (source, hovered) = hoverState()
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(animateColorAsState(if (hovered) Ink.Text.copy(alpha = 0.10f) else background, tween(140), label = "ib").value)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(size * 0.5f)) }
}

/** A pill-shaped button: filled for the main action, outlined otherwise. */
@Composable
fun Pill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, icon: ImageVector? = null) {
    val (source, hovered) = hoverState()
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(
                animateColorAsState(
                    when {
                        filled -> if (hovered) Ink.Cream else Ink.Text
                        hovered -> Ink.Text.copy(alpha = 0.14f)
                        else -> Ink.Text.copy(alpha = 0.07f)
                    },
                    tween(150), label = "pill",
                ).value,
            )
            .then(if (filled) Modifier else Modifier.border(1.dp, Ink.Line, shape))
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = if (filled) Ink.Bg else Ink.Text, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (filled) Ink.Bg else Ink.Text, maxLines = 1)
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val (source, hovered) = hoverState()
    Box(
        Modifier
            .clip(shape)
            .background(animateColorAsState(if (selected) Ink.Ember else if (hovered) Ink.Raised else Ink.Surface, tween(200), label = "chip").value)
            .border(1.dp, animateColorAsState(if (selected) Ink.Ember else Ink.Line, tween(200), label = "chipb").value, shape)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color(0xFF1A0B02) else Ink.Text)
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, maxLines = 1)
        }
    }
}

fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

fun Song.subtitleLine(): String = listOfNotNull(artist.takeIf { it.isNotBlank() }, albumName?.takeIf { it.isNotBlank() }).joinToString(" · ")

/** A track row: number or cover, title and credit, with actions that show on hover. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    index: Int? = null,
    playing: Boolean = false,
    liked: Boolean,
    onPlay: () -> Unit,
    onLike: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SongMenu(song) { SongRowBody(song, index, playing, liked, onPlay, onLike, onPlayNext, onQueue, modifier) }
}

@Composable
private fun SongRowBody(song: Song, index: Int?, playing: Boolean, liked: Boolean, onPlay: () -> Unit, onLike: () -> Unit, onPlayNext: () -> Unit, onQueue: () -> Unit, modifier: Modifier) {
    val play by androidx.compose.runtime.rememberUpdatedState(onPlay)
    val (source, hovered) = hoverState()
    WarmOnHover(hovered, song.videoId)
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                animateColorAsState(
                    when {
                        playing -> Ink.Ember.copy(alpha = 0.12f)
                        hovered -> Ink.Text.copy(alpha = 0.06f)
                        else -> Color.Transparent
                    },
                    tween(150), label = "row",
                ).value,
            )
            .hoverable(source)
            .clickable(interactionSource = source, indication = null) { play() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                if (playing) Equalizer() else Text(
                    (index + 1).toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink.Muted,
                )
            }
        }
        Cover(song.thumbnailUrl, Modifier.size(44.dp), radius = 8.dp, px = 120)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (playing) Ink.Ember else Ink.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(song.subtitleLine(), style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hovered) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconBtn(Icons.Rounded.SkipNext, "Play next", onPlayNext, size = 34.dp, tint = Ink.Muted)
                IconBtn(Icons.Rounded.PlaylistAdd, "Add to queue", onQueue, size = 34.dp, tint = Ink.Muted)
            }
        }
        IconBtn(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            "Like", onLike, size = 34.dp, tint = if (liked) Ink.Ember else Ink.Muted,
        )
        Text(
            song.durationText.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Muted,
            modifier = Modifier.width(52.dp).padding(start = 6.dp),
        )
    }
}

/** Three bars that dance while a song plays. */
@Composable
fun Equalizer(modifier: Modifier = Modifier, color: Color = Ink.Ember) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    val hs = listOf(520, 380, 640).mapIndexed { i, ms ->
        t.animateFloat(0.25f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(ms), androidx.compose.animation.core.RepeatMode.Reverse, androidx.compose.animation.core.StartOffset(i * 120)), label = "b$i")
    }
    Row(modifier.size(18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        hs.forEach { h -> Box(Modifier.width(4.dp).fillMaxHeight(h.value).clip(RoundedCornerShape(2.dp)).background(color)) }
    }
}

/** Fades and rises into place, a beat after [index]. */
@Composable
fun Appear(index: Int = 0, content: @Composable () -> Unit) {
    if (index > 5) { content(); return }
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(index * 25L); a.animateTo(1f, tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 10f }) { content() }
}


private val sizedTail = Regex("=[wsh]\\d+[^/?]*$")

/** The same picture at [px]: YouTube hands out 60-pixel thumbnails, but its image host will resize on request. */
fun sharp(url: String, px: Int): String = when {
    "googleusercontent.com" in url || "ggpht.com" in url -> url.replace(sizedTail, "=w$px-h$px-l90-rj")
    "i.ytimg.com/vi/" in url -> url.substringBefore('?').replace(Regex("/(default|mqdefault|hqdefault|sddefault)\\.jpg$"), if (px > 480) "/sddefault.jpg" else "/hqdefault.jpg")
    else -> url
}
