package com.samusic.app.ui.samusic

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime

/*
 * Samusic's own touches: small, self-contained animated pieces that give the
 * app its identity. Every animated value is read inside a draw or graphics
 * layer block, so the loops redraw without recomposing anything.
 */

/**
 * A warm glow pooled in two corners behind the content. Painted once per
 * size change — nothing animates, so it costs no frames while scrolling.
 */
@Composable
fun Modifier.auroraBackdrop(paused: Boolean = false): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val strength = if (dark) 0.22f else 0.14f
    val warm = scheme.primary
    val cool = scheme.tertiary
    return this.drawWithCache {
        val r = maxOf(size.width, size.height) * 0.7f
        val topLeft = Offset(size.width * 0.05f, size.height * 0.0f)
        val bottomRight = Offset(size.width * 1.0f, size.height * 0.95f)
        val brushA = Brush.radialGradient(listOf(warm.copy(alpha = strength), Color.Transparent), topLeft, r)
        val brushB = Brush.radialGradient(listOf(cool.copy(alpha = strength * 0.55f), Color.Transparent), bottomRight, r * 0.9f)
        onDrawBehind {
            drawCircle(brushA, r, topLeft)
            drawCircle(brushB, r * 0.9f, bottomRight)
        }
    }
}

@Composable
fun AuroraBackdrop(modifier: Modifier = Modifier, paused: Boolean = false) {
    Box(modifier.fillMaxSize().auroraBackdrop(paused))
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** Four bouncing bars: the "this is playing" mark. Settles to a calm baseline when paused. */
@Composable
fun LiveEqualizer(
    playing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
) {
    val transition = rememberInfiniteTransition(label = "eq")
    val periods = intArrayOf(520, 710, 430, 640)
    val bars = periods.mapIndexed { i, ms ->
        transition.animateFloat(
            0.25f, 1f,
            infiniteRepeatable(tween(ms, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "eq$i",
        )
    }
    val live by animateFloatAsState(if (playing) 1f else 0f, tween(300), label = "eqLive")
    Canvas(modifier.size(size)) {
        val gap = this.size.width * 0.12f
        val barW = (this.size.width - gap * 3) / 4f
        bars.forEachIndexed { i, state ->
            val level = 0.22f + (state.value - 0.22f) * live
            val h = this.size.height * level.coerceIn(0.15f, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), this.size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}

/** A greeting for the hour. Slides up and fades in once, then costs nothing. */
@Composable
fun SamusicGreeting(name: String, modifier: Modifier = Modifier) {
    val hour = remember { LocalTime.now().hour }
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Night owl hours"
    }
    val scheme = MaterialTheme.colorScheme
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    val brush = remember(scheme.primary, scheme.secondary) {
        Brush.horizontalGradient(listOf(scheme.primary, scheme.secondary))
    }
    Text(
        text = if (name.isBlank()) greeting else "$greeting, $name",
        modifier = modifier.graphicsLayer {
            alpha = reveal.value
            translationY = (1f - reveal.value) * 24f
        },
        style = TextStyle(
            brush = brush,
            fontSize = 28.sp,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        ),
    )
}

/** The settings colophon: version, a beating heart, and who made it. */
@Composable
fun MadeWithLove(version: String, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "heart")
    val beat by transition.animateFloat(
        1f, 1.3f,
        infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "heartBeat",
    )
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val uriHandler = LocalUriHandler.current
    var burst by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    Box(modifier, contentAlignment = Alignment.Center) {
    ConfettiBurst(burst, Modifier.matchParentSize())
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "Samusic $version",
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            textAlign = TextAlign.Center,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Made with love ", style = MaterialTheme.typography.bodyMedium, color = muted)
            Text(
                "♥",
                color = MaterialTheme.colorScheme.tertiary,
                fontSize = 18.sp,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = beat
                        scaleY = beat
                    }
                    .clickable { burst++ },
            )
            Text(" by ", style = MaterialTheme.typography.bodyMedium, color = muted)
            Text(
                "Samuel Bempah",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { uriHandler.openUri("https://github.com/SamuelBempah") },
            )
        }
    }
    }
}


private val CONFETTI = listOf(0xFFFF7A3D, 0xFFF3EDE2, 0xFF7BE0C3, 0xFFFF6B9A, 0xFFF0DDB0, 0xFF4FC3FF)

/** Lets the app supply the Home header (greeting, streak, goal) to the shared Home screen. */
/** The Offline Stash playlist card, shown where the home feed says there is no connection. */
val LocalSamusicOfflineStash = androidx.compose.runtime.staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

val LocalSamusicHomeHeader = androidx.compose.runtime.staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

/**
 * A burst of confetti from the middle of its box whenever [trigger] goes up.
 * One animated clock drives every particle; nothing runs between bursts.
 */
@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier) {
    val clock = remember { androidx.compose.animation.core.Animatable(1f) }
    val particles = remember(trigger) {
        val rnd = kotlin.random.Random(trigger * 7919 + 13)
        List(90) {
            val angle = rnd.nextFloat() * (2f * Math.PI.toFloat())
            val speed = 260f + rnd.nextFloat() * 620f
            floatArrayOf(
                kotlin.math.cos(angle) * speed,
                kotlin.math.sin(angle) * speed - 380f,
                rnd.nextFloat() * 360f,
                (rnd.nextFloat() - 0.5f) * 900f,
                6f + rnd.nextFloat() * 8f,
                rnd.nextInt(CONFETTI.size).toFloat(),
            )
        }
    }
    androidx.compose.runtime.LaunchedEffect(trigger) {
        if (trigger > 0) {
            clock.snapTo(0f)
            clock.animateTo(1f, tween(2000, easing = LinearEasing))
        }
    }
    Canvas(modifier) {
        val t = clock.value
        if (t >= 1f) return@Canvas
        val secs = t * 2f
        val origin = Offset(size.width / 2f, size.height * 0.4f)
        val density = this.density
        particles.forEach { p ->
            val x = origin.x + p[0] * secs * density * 0.55f
            val y = origin.y + (p[1] * secs + 900f * secs * secs) * density * 0.55f
            val alpha = (1f - t * t).coerceIn(0f, 1f)
            val color = Color(CONFETTI[p[5].toInt()]).copy(alpha = alpha)
            rotate(p[2] + p[3] * secs, Offset(x, y)) {
                drawRect(color, Offset(x - p[4] * density / 2f, y - p[4] * density / 4f), Size(p[4] * density, p[4] * density / 2f))
            }
        }
    }
}
