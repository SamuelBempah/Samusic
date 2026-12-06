package com.samusic.desktop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The opener: a warm glow blooms, five bars spring up into the waveform while rings ripple out from it,
 * the wordmark rises letter by letter, then the whole screen lifts away and dissolves into the app.
 */
@Composable
fun Splash(onFinished: () -> Unit) {
    val heights = remember { floatArrayOf(0.34f, 0.62f, 0.9f, 0.54f, 0.4f) }
    val grow = remember { List(5) { Animatable(0f) } }
    val glow = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val letters = remember { List(7) { Animatable(0f) } }
    val tag = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { glow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
            grow.forEachIndexed { i, a -> launch { delay(180L + i * 80L); a.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 230f)) } }
            launch { delay(420); ring.animateTo(1f, tween(1500, easing = LinearEasing)) }
            letters.forEachIndexed { i, a -> launch { delay(620L + i * 55L); a.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 300f)) } }
            launch { delay(1100); tag.animateTo(1f, tween(500)) }
            launch { delay(900); repeat(2) { pulse.animateTo(1f, tween(380)); pulse.animateTo(0f, tween(380)) } }
        }
        delay(250)
        lift.animateTo(1f, tween(620, easing = CubicBezierEasing(0.7f, 0f, 0.84f, 0f)))
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = 1f - lift.value
            scaleX = 1f + lift.value * 0.18f
            scaleY = 1f + lift.value * 0.18f
        }.background(Color(0xFF0C0B0A)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2 - 40f)
            val r = size.minDimension * (0.55f + 0.05f * pulse.value)
            drawCircle(Brush.radialGradient(listOf(Ink.Ember.copy(alpha = 0.34f * glow.value), Ink.EmberDeep.copy(alpha = 0.10f * glow.value), Color.Transparent), c, r), r, c)
            for (i in 0 until 3) {
                val t = ((ring.value * 1.35f) - i * 0.22f).coerceIn(0f, 1f)
                if (t > 0f && t < 1f) drawCircle(Ink.Ember.copy(alpha = (1f - t) * 0.45f), size.minDimension * (0.12f + t * 0.5f), c, style = Stroke(2.5f))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(width = 220.dp, height = 160.dp)) {
                val barW = size.width * 0.11f
                val step = size.width * 0.2f
                heights.forEachIndexed { i, hf ->
                    val h = size.height * hf * grow[i].value * (1f + 0.06f * pulse.value)
                    val x = size.width / 2f + (i - 2) * step
                    val col = if (i == 2) Ink.Ember else Ink.Text
                    drawRoundRect(col.copy(alpha = 0.18f), Offset(x - barW, (size.height - h) / 2f - 6f), Size(barW * 2f, h + 12f), CornerRadius(barW))
                    drawRoundRect(col, Offset(x - barW / 2f, (size.height - h) / 2f), Size(barW, h.coerceAtLeast(0f)), CornerRadius(barW / 2f))
                }
            }
            Spacer(Modifier.height(20.dp))
            Row {
                "Samusic".forEachIndexed { i, ch ->
                    Text(
                        ch.toString(),
                        Modifier.graphicsLayer { alpha = letters[i].value; translationY = (1f - letters[i].value) * 44f },
                        style = TextStyle(color = Ink.Text, fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 60.sp, letterSpacing = (-1).sp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "MUSIC, IN MOTION",
                Modifier.graphicsLayer { alpha = tag.value; translationY = (1f - tag.value) * 10f },
                style = TextStyle(color = Ink.Muted, fontSize = 13.sp, letterSpacing = 5.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}
