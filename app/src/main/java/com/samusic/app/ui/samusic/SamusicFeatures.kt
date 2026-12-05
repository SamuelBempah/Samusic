package com.samusic.app.ui.samusic

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samusic.app.ui.theme.SamusicSerif
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Cold-start splash: five bars spring up one after another into the Samusic
 * waveform, the wordmark rises under them, then the whole thing dissolves into
 * the app. Swallows touches while it plays and calls [onFinished] when done.
 */
@Composable
fun SamusicIntro(onFinished: () -> Unit) {
    val heights = remember { floatArrayOf(0.34f, 0.62f, 0.9f, 0.54f, 0.4f) }
    val grow = remember { List(5) { Animatable(0f) } }
    val word = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            grow.forEachIndexed { i, a ->
                launch {
                    delay(i * 70L)
                    a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f))
                }
            }
            launch {
                delay(380)
                word.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            }
        }
        delay(320)
        fade.animateTo(0f, tween(360))
        onFinished()
    }
    val ember = Color(0xFFFF7A3D)
    val cream = Color(0xFFF3EDE2)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Color(0xFF0C0B0A))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(width = 150.dp, height = 110.dp)) {
                val barW = size.width * 0.11f
                val step = size.width * 0.2f
                heights.forEachIndexed { i, hf ->
                    val h = size.height * hf * grow[i].value
                    val x = size.width / 2f + (i - 2) * step
                    drawRoundRect(
                        color = if (i == 2) ember else cream,
                        topLeft = Offset(x - barW / 2f, (size.height - h) / 2f),
                        size = Size(barW, h.coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(barW / 2f),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Samusic",
                modifier = Modifier.graphicsLayer {
                    alpha = word.value
                    translationY = (1f - word.value) * 28f
                },
                style = TextStyle(
                    color = cream,
                    fontFamily = SamusicSerif,
                    fontWeight = FontWeight.W700,
                    fontSize = 40.sp,
                    letterSpacing = (-0.8).sp,
                ),
            )
        }
    }
}

/**
 * Two firm jolts inside a short window skip to the next song: [onShake] runs,
 * with a small buzz. Listens only while [enabled] and this is composed.
 */
@Composable
fun ShakeToSkip(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val current by rememberUpdatedState(onShake)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var firstJolt = 0L
        var lastJolt = 0L
        var jolts = 0
        var lastFire = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) /
                    SensorManager.GRAVITY_EARTH
                if (g < 2.6f) return
                val t = e.timestamp / 1_000_000L
                if (t - lastJolt < 120) return
                lastJolt = t
                if (t - firstJolt > 700) {
                    firstJolt = t
                    jolts = 1
                } else {
                    jolts++
                }
                if (jolts >= 2 && t - lastFire > 1500) {
                    lastFire = t
                    jolts = 0
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    current()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener) }
    }
}
