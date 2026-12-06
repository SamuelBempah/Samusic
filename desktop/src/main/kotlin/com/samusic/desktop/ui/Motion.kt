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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import kotlinx.coroutines.launch

/** Mouse-wheel scrolling that glides instead of stepping. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.smoothWheel(state: ScrollableState): Modifier = composed {
    val scope = rememberCoroutineScope()
    onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { e ->
        val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: return@onPointerEvent
        e.changes.forEach { it.consume() }
        scope.launch { state.animateScrollBy(dy * 110f, tween(340, easing = FastOutSlowInEasing)) }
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
