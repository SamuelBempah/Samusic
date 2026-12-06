package com.samusic.desktop.play

import androidx.compose.ui.graphics.ImageBitmap
import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.canvas.CanvasLookup
import com.samusic.app.data.innertube.InnerTubeXResolver
import com.samusic.app.data.model.Song
import com.samusic.desktop.data.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * The moving picture behind the cover on the player stage: the song's canvas
 * loop where one exists, else its YouTube video, else nothing (the cover
 * stays). Runs only while the stage is open, so a closed stage costs nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
object Backdrop {
    enum class Kind { None, Canvas, Video }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val canvas = VideoFrames(width = 1080, height = 1080, fps = 24)
    private val video = VideoFrames(width = 1280, height = 720, fps = 24)

    private val wanted = MutableStateFlow(false)
    private val _status = MutableStateFlow("")
    /** Why there is no picture, when there is none. */
    val status: StateFlow<String> = _status.asStateFlow()

    private val _kind = MutableStateFlow(Kind.None)
    val kind: StateFlow<Kind> = _kind.asStateFlow()

    /** The loop's or video's aspect ratio, for the stage to lay it out. */
    private val _aspect = MutableStateFlow(16f / 9f)
    val aspect: StateFlow<Float> = _aspect.asStateFlow()

    val frame: StateFlow<ImageBitmap?> = _kind
        .flatMapLatest {
            when (it) {
                Kind.Canvas -> canvas.frame
                Kind.Video -> video.frame
                Kind.None -> flowOf(null)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private var job: Job? = null
    private val videoIds = HashMap<String, String?>()

    init {
        scope.launch {
            combine(Player.current, wanted, Settings.videoBackdrop, Settings.animatedCanvas) { song, on, v, c ->
                Request(song, on, v, c)
            }.distinctUntilChanged().collect { restart(it) }
        }
    }

    private data class Request(val song: Song?, val on: Boolean, val video: Boolean, val canvas: Boolean)

    /** Tells the backdrop whether anything is showing it. */
    fun setWanted(on: Boolean) { wanted.value = on }

    private fun restart(r: Request) {
        job?.cancel()
        canvas.stop()
        video.stop()
        _kind.value = Kind.None
        val song = r.song ?: return
        _status.value = ""
        if (!r.on || (!r.video && !r.canvas)) return
        job = scope.launch {
            try {
                if (r.canvas && showCanvas(song)) return@launch
                if (r.video) showVideo(song)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No picture beats an error: the cover stays.
            }
        }
    }

    private suspend fun showCanvas(song: Song): Boolean {
        val art = CanvasLookup.canvasFor(song) ?: return false
        val url = art.portraitUrl ?: art.url
        val local = if (url.substringBefore('?').endsWith(".m3u8")) url else StreamProxy.serve(url, emptyMap(), "mp4")
        canvas.load(local, 0L, playing = true)
        _aspect.value = 1f
        _kind.value = Kind.Canvas
        return true
    }

    private suspend fun showVideo(song: Song) {
        _status.value = "Looking for the video…"
        val id = synchronized(videoIds) { videoIds.containsKey(song.videoId) }.let { known ->
            if (known) synchronized(videoIds) { videoIds[song.videoId] }
            else {
                val found = if (song.isVideo) song.videoId
                else runCatching { YtMusicRepository.resolveVideo(song)?.videoId }.getOrNull()
                synchronized(videoIds) { videoIds[song.videoId] = found }
                found
            }
        } ?: run { _status.value = "No music video found"; return }
        // JavaFX decodes only H.264 in MP4, so ask again, skipping the clients that hand out other codecs.
        var stream: InnerTubeXResolver.VideoStream? = null
        val skip = HashSet<String>()
        for (attempt in 0 until 5) {
            val cap = if (attempt < 3) 720 else 480
            // Asked plainly, then as age-restricted — the phone does the same, and some videos only answer the second way.
            val got = runCatching { InnerTubeXResolver.extractVideo(id, cap, skip) }.getOrNull()
                ?: runCatching { InnerTubeXResolver.extractVideo(id, cap, skip, ageRestricted = true) }.getOrNull()
            if (got == null) { _status.value = "No video stream for this song"; return }
            if (got.aspect < 1.2f) { _status.value = "This song's video is just its cover"; return }
            if (got.mimeType.contains("mp4", ignoreCase = true)) { stream = got; break }
            skip += got.profileId
        }
        val st = stream ?: run { _status.value = "Video only comes in a format this player can't decode"; return }
        _status.value = "Video"
        val start = audioClock(song, id)
        video.load(StreamProxy.serve(st.url, st.headers, "mp4"), start, Player.playing.value) {
            if (_kind.value == Kind.Video) _kind.value = Kind.None
        }
        _aspect.value = st.aspect
        _kind.value = Kind.Video
        follow(song, id)
    }

    /** Where in the video the audio is: the same moment, mapped when the cut differs. */
    private fun audioClock(song: Song, videoId: String): Long {
        val pos = Player.positionMs.value
        val map = runCatching { YtMusicRepository.versionTimeMap(song.videoId, videoId) }.getOrNull()
        return runCatching { map?.map(pos) }.getOrNull() ?: pos
    }

    /** Holds the picture to the audio: play state, and the moment. */
    private suspend fun follow(song: Song, videoId: String) {
        var last = Player.playing.value
        while (currentCoroutineContext().isActive) {
            delay(600)
            val playing = Player.playing.value
            if (playing != last) { video.setPlaying(playing); last = playing }
            val target = audioClock(song, videoId)
            val now = suspendCancellableCoroutine<Long?> { c -> video.timeMs { c.resume(it) } } ?: continue
            val drift = now - target
            when {
                abs(drift) > 900 -> video.seek(target)
                abs(drift) > 80 -> video.setRate(if (drift > 0) 0.96 else 1.04)
                else -> video.setRate(1.0)
            }
        }
    }
}
