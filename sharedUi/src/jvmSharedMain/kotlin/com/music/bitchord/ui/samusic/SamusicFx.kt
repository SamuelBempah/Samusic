package com.music.bitchord.ui.samusic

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
 * Slow drifting aurora — three soft blobs of the theme's violet, cyan and pink
 * wandering behind the content. Sits at the back of a screen; draws nothing
 * heavy (three radial gradients) and stops moving while [paused].
 */
@Composable
fun Modifier.auroraBackdrop(paused: Boolean = false): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val strength = if (dark) 0.30f else 0.16f
    val a = scheme.primary
    val b = scheme.secondary
    val c = scheme.tertiary
    val transition = rememberInfiniteTransition(label = "aurora")
    val t1 by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(19000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "aurora1",
    )
    val t2 by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(26000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "aurora2",
    )
    val t3 by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(33000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "aurora3",
    )
    return this.drawBehind {
                val w = size.width
                val h = size.height
                val r = maxOf(w, h) * 0.62f
                fun blob(color: Color, cx: Float, cy: Float) {
                    val center = Offset(cx, cy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(color.copy(alpha = strength), Color.Transparent),
                            center = center,
                            radius = r,
                        ),
                        radius = r,
                        center = center,
                    )
                }
                val p = if (paused) {
                    floatArrayOf(0.2f, 0.1f, 0.85f, 0.35f, 0.4f, 0.8f)
                } else {
                    floatArrayOf(0.1f + 0.5f * t1, 0.05f + 0.25f * t2, 0.95f - 0.5f * t2, 0.25f + 0.3f * t3, 0.2f + 0.6f * t3, 0.9f - 0.3f * t1)
                }
                blob(a, w * p[0], h * p[1])
                blob(b, w * p[2], h * p[3])
                blob(c, w * p[4], h * p[5])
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

/** A greeting for the hour, in a gradient that slowly slides through the text. */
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
    val transition = rememberInfiniteTransition(label = "greeting")
    val slide by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Reverse),
        label = "greetingSlide",
    )
    val colors = listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.primary)
    val brush = Brush.linearGradient(
        colors = colors,
        start = Offset(slide * 400f - 200f, 0f),
        end = Offset(slide * 400f + 500f, 120f),
    )
    Text(
        text = "$greeting, $name",
        modifier = modifier,
        style = TextStyle(
            brush = brush,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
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
    Column(
        modifier = modifier,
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
                modifier = Modifier.graphicsLayer {
                    scaleX = beat
                    scaleY = beat
                },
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
