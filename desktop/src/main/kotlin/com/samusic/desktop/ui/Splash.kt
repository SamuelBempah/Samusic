package com.samusic.desktop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cold-start splash, the same as the phone's: five bars spring up into the waveform, the wordmark rises, it dissolves. */
@Composable
fun Splash(onFinished: () -> Unit) {
    val heights = remember { floatArrayOf(0.34f, 0.62f, 0.9f, 0.54f, 0.4f) }
    val grow = remember { List(5) { Animatable(0f) } }
    val word = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            grow.forEachIndexed { i, a -> launch { delay(i * 70L); a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) } }
            launch { delay(380); word.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
        }
        delay(320)
        fade.animateTo(0f, tween(360))
        onFinished()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color(0xFF0C0B0A)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(width = 150.dp, height = 110.dp)) {
                val barW = size.width * 0.11f
                val step = size.width * 0.2f
                heights.forEachIndexed { i, hf ->
                    val h = size.height * hf * grow[i].value
                    val x = size.width / 2f + (i - 2) * step
                    drawRoundRect(
                        color = if (i == 2) Ink.Ember else Ink.Text,
                        topLeft = Offset(x - barW / 2f, (size.height - h) / 2f),
                        size = Size(barW, h.coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(barW / 2f),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Samusic",
                Modifier.graphicsLayer { alpha = word.value; translationY = (1f - word.value) * 28f },
                style = TextStyle(color = Ink.Text, fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = (-0.8).sp),
            )
        }
    }
}
