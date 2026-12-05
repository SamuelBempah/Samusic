package com.samusic.app.ui.onboarding

import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.samusic.app.data.Http
import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.innertube.InnerTubeXResolver
import com.samusic.app.data.model.SearchFilter
import com.samusic.app.data.model.SearchResult
import com.samusic.app.data.settings.AppSettings
import com.samusic.app.playback.ChunkedDataSource
import com.samusic.app.ui.rememberIsForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** How long each music video holds the welcome screen before the next one fades in. */
private const val CLIP_MS = 14_000L

/** Past the usual intro, where the picture is moving. */
private const val CLIP_START_MS = 18_000L

/**
 * Music videos playing silently behind the welcome screen, one after another,
 * crossfading through the gradient. They come from a plain public search, so
 * nothing about the person is needed; if the search, the stream or the network
 * lets it down the gradient simply carries on alone. Follows the Video
 * backdrop setting.
 */
@OptIn(UnstableApi::class)
@Composable
fun WelcomeVideoBackdrop(modifier: Modifier = Modifier, maxAlpha: Float = 0.62f) {
    val enabled by AppSettings.videoBackdrop.collectAsStateWithLifecycle()
    val foreground = rememberIsForeground()
    if (!enabled || !foreground) return

    val context = LocalContext.current
    var ids by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        val found = LinkedHashSet<String>()
        for (query in listOf("official music video", "best music videos")) {
            YtMusicRepository.search(query, SearchFilter.VIDEOS).getOrNull()
                ?.filterIsInstance<SearchResult.Track>()
                ?.forEach { found += it.song.videoId }
            if (found.size >= 6) break
        }
        ids = found.take(6)
    }

    val frames = remember { MutableStateFlow(0) }
    val exo = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    frames.value++
                }
            })
        }
    }
    DisposableEffect(Unit) { onDispose { exo.release() } }

    var view by remember { mutableStateOf<TextureView?>(null) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }
    val fade = remember { Animatable(0f) }
    val metered = AppSettings.meteredConnection.value == true

    LaunchedEffect(ids, view) {
        val target = view ?: return@LaunchedEffect
        if (ids.isEmpty()) return@LaunchedEffect
        exo.setVideoTextureView(target)
        var index = 0
        var misses = 0
        while (isActive && misses < ids.size) {
            val id = ids[index++ % ids.size]
            val stream = runCatching {
                withContext(Dispatchers.IO) { InnerTubeXResolver.extractVideo(id, if (metered) 360 else 720) }
            }.getOrNull()
            if (stream == null || stream.aspect < 1.2f) {
                misses++
                continue
            }
            fade.animateTo(0f, tween(500))
            val upstream = OkHttpDataSource.Factory(Http.client).setDefaultRequestProperties(stream.headers)
            val source = ProgressiveMediaSource.Factory(ChunkedDataSource.Factory(upstream, 1L * 1024 * 1024))
                .createMediaSource(MediaItem.fromUri(stream.url))
            val before = frames.value
            aspect = stream.aspect
            exo.setMediaSource(source, CLIP_START_MS)
            exo.playWhenReady = true
            exo.prepare()
            val landed = withTimeoutOrNull(9_000) { frames.first { it > before } }
            if (landed == null) {
                misses++
                continue
            }
            misses = 0
            fade.animateTo(1f, tween(1200))
            delay(CLIP_MS)
        }
        fade.animateTo(0f, tween(600))
    }

    Box(modifier.clipToBounds().graphicsLayer { alpha = fade.value * maxAlpha }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    isOpaque = false
                    view = this
                }
            },
            onRelease = { if (view === it) view = null },
            // Cropped to fill, whatever the picture's own shape.
            modifier = Modifier.layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val boundsAspect = width.toFloat() / height.coerceAtLeast(1)
                val (w, h) = if (boundsAspect > aspect) {
                    width to (width / aspect).roundToInt()
                } else {
                    (height * aspect).roundToInt() to height
                }
                val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                layout(width, height) { placeable.place((width - w) / 2, (height - h) / 2) }
            },
        )
    }
}
