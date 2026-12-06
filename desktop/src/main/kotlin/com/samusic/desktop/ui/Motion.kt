package com.samusic.desktop.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import kotlinx.coroutines.launch

/**
 * Wheel scrolling that glides: every notch adds to a distance still to travel, and one loop spends a share
 * of it each frame, so quick spins build up speed and the page eases to a stop — at whatever rate the screen draws.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.smoothWheel(state: ScrollableState): Modifier = composed {
    val scope = rememberCoroutineScope()
    val pending = remember { floatArrayOf(0f) }
    val job = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { e ->
        val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: return@onPointerEvent
        if (dy == 0f) return@onPointerEvent
        e.changes.forEach { it.consume() }
        pending[0] += dy * 84f
        if (job[0]?.isActive != true) {
            job[0] = scope.launch {
                var last = withFrameNanos { it }
                while (kotlin.math.abs(pending[0]) > 0.4f) {
                    val now = withFrameNanos { it }
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    last = now
                    // spend ~14% per 1/120 s: an exponential ease that is frame-rate independent
                    val share = 1f - kotlin.math.exp(-dt * 18f)
                    val step = pending[0] * share
                    val used = state.scrollBy(step)
                    pending[0] -= step
                    if (kotlin.math.abs(used) < kotlin.math.abs(step) * 0.5f) pending[0] = 0f // hit an edge
                }
                pending[0] = 0f
            }
        }
    }
}

@Composable
fun SmoothColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(modifier.smoothWheel(state), state = state, contentPadding = contentPadding, content = content)
}

/** Tells [action] whenever the wheel turns over this element, without taking the event. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.onWheel(action: () -> Unit): Modifier =
    onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { action() }


/** A dialog's card eases in: a small rise and scale, with a fade. */
fun Modifier.popIn(): Modifier = composed {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { a.animateTo(1f, androidx.compose.animation.core.spring(0.78f, 420f)) }
    graphicsLayer { alpha = a.value.coerceIn(0f, 1f); scaleX = 0.92f + 0.08f * a.value; scaleY = 0.92f + 0.08f * a.value; translationY = (1f - a.value) * 24f }
}

/** A soft moving highlight, the placeholder for things still loading. */
fun Modifier.shimmer(): Modifier = composed {
    val t by androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer").animateFloat(
        -1f, 2f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.LinearEasing)), label = "s",
    )
    drawWithContent {
        drawContent()
        val x = size.width * t
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.07f), androidx.compose.ui.graphics.Color.Transparent), startX = x - size.width * 0.4f, endX = x + size.width * 0.4f))
    }
}
