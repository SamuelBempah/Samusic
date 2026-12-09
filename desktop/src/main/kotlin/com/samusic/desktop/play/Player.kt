package com.samusic.desktop.play

import com.samusic.app.data.TrackLog
import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.innertube.InnerTubeXResolver
import com.samusic.app.data.model.Song
import com.samusic.desktop.data.Library
import com.samusic.desktop.data.Stash
import com.samusic.desktop.data.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class Repeat { Off, All, One }

/**
 * The queue, and what is playing from it. One of these for the whole app;
 * the screens only read its flows and call its verbs.
 */
object Player {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = AudioEngine(onEnded = { scope.launch { advance(auto = true) } }, onFailed = ::failed)

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _index = MutableStateFlow(-1)
    val index: StateFlow<Int> = _index.asStateFlow()

    private val _current = MutableStateFlow<Song?>(null)
    val current: StateFlow<Song?> = _current.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeat = MutableStateFlow(Repeat.Off)
    val repeat: StateFlow<Repeat> = _repeat.asStateFlow()

    val positionMs: StateFlow<Long> get() = engine.positionMs
    val durationMs: StateFlow<Long> get() = engine.durationMs
    val playing: StateFlow<Boolean> get() = engine.playing
    val buffering: StateFlow<Boolean> get() = engine.buffering

    private var loadJob: Job? = null
    private val history = ArrayDeque<Int>()
    private var failures = 0

    init {
        engine.setVolume(Settings.volume.value)
    }

    fun setSpeed(r: Double) = engine.setSpeed(r)
    fun setBands(g: List<Double>) = engine.setBands(g)

    fun setVolume(level: Float) {
        Settings.setVolume(level)
        engine.setVolume(level)
    }

    /** Replaces the queue with [songs] and starts at [start]. */
    fun playQueue(songs: List<Song>, start: Int = 0) {
        if (songs.isEmpty()) return
        _queue.value = songs
        history.clear()
        failures = 0
        playIndex(start.coerceIn(songs.indices))
    }

    fun play(song: Song) = playQueue(listOf(song), 0).also { startRadio(song) }

    fun playIndex(i: Int) {
        val song = _queue.value.getOrNull(i) ?: return
        _index.value = i
        _current.value = song
        _message.value = null
        _loading.value = true
        Library.recent.push(song)
        Stash.note(song)
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val downloaded = com.samusic.desktop.data.Downloads.file(song.videoId)
                val saved = downloaded ?: Stash.file(song.videoId)
                if (downloaded != null || Stash.has(song.videoId)) {
                    // Saved on this PC: no network needed.
                    _loading.value = false
                    engine.load(saved.toURI().toString())
                } else {
                    if (Stash.offline.value) error("No connection — this song isn't downloaded or in your Offline Stash")
                    val stream = resolve(song.videoId)
                    _loading.value = false
                    engine.load(StreamProxy.serve(stream.url, stream.headers, "m4a"))
                    Stash.offer(song, stream.url, stream.headers)
                    prefetchNext()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TrackLog.w("Player", "couldn't open ${song.videoId}: ${e.message}")
                _loading.value = false
                failed(e.message ?: "Couldn't play this one")
            }
        }
    }

    private val streams = LinkedHashMap<String, Pair<InnerTubeXResolver.Extracted, Long>>()

    suspend fun streamFor(videoId: String) = resolve(videoId)

    private suspend fun resolve(videoId: String): InnerTubeXResolver.Extracted {
        synchronized(streams) {
            streams[videoId]?.takeIf { System.currentTimeMillis() - it.second < 3_600_000 }?.let { return it.first }
        }
        val got = InnerTubeXResolver.extract(videoId, maxKbps = 192, requireM4a = true)
            ?: error("No audio stream found")
        synchronized(streams) {
            streams[videoId] = got to System.currentTimeMillis()
            while (streams.size > 12) streams.remove(streams.keys.first())
        }
        return got
    }

    /** Opens the next song's stream address ahead of time, so the change is instant. */
    private fun prefetchNext() {
        val next = peekNext() ?: return
        scope.launch { runCatching { resolve(next.videoId) } }
    }

    private fun peekNext(): Song? {
        val q = _queue.value
        val i = _index.value
        return when {
            _repeat.value == Repeat.One -> q.getOrNull(i)
            _shuffle.value -> null
            else -> q.getOrNull(i + 1)
        }
    }

    private fun failed(message: String) {
        _message.value = message
        // A song that won't open shouldn't stall the queue, but nor should a dead network skip forever.
        if (++failures <= 3) scope.launch { advance(auto = true) }
    }

    fun toggle() {
        if (_current.value == null) return
        if (engine.playing.value) engine.pause() else engine.play()
    }

    fun seek(ms: Long) = engine.seek(ms.coerceIn(0L, engine.durationMs.value.coerceAtLeast(0L)))

    fun next() { scope.launch { advance(auto = false) } }

    fun previous() {
        if (engine.positionMs.value > 3_000 || history.isEmpty()) {
            engine.seek(0)
        } else {
            playIndex(history.removeLast())
        }
    }

    private suspend fun advance(auto: Boolean) {
        val q = _queue.value
        val i = _index.value
        if (q.isEmpty()) return
        if (auto && _repeat.value == Repeat.One) {
            engine.seek(0); engine.play(); return
        }
        history.addLast(i)
        if (history.size > 100) history.removeFirst()
        val next = when {
            _shuffle.value && q.size > 1 -> (q.indices - i).random()
            i + 1 < q.size -> i + 1
            _repeat.value == Repeat.All -> 0
            else -> -1
        }
        if (next >= 0) {
            playIndex(next)
            return
        }
        if (Settings.autoplay.value) {
            val song = q[i]
            val more = runCatching { YtMusicRepository.radio(song.videoId).getOrDefault(emptyList()) }
                .getOrDefault(emptyList())
                .filter { r -> q.none { it.videoId == r.videoId } }
            if (more.isNotEmpty()) {
                _queue.value = q + more
                playIndex(q.size)
                return
            }
        }
        engine.pause()
        engine.seek(0)
    }

    /** Keeps the song after this one coming from the same radio, once it is the only one. */
    private fun startRadio(song: Song) {
        if (!Settings.autoplay.value) return
        scope.launch {
            val more = runCatching { YtMusicRepository.radio(song.videoId).getOrDefault(emptyList()) }
                .getOrDefault(emptyList())
                .filter { it.videoId != song.videoId }
            if (more.isNotEmpty() && _queue.value.size == 1 && _current.value?.videoId == song.videoId) {
                _queue.value = listOf(song) + more
            }
        }
    }

    fun toggleShuffle() { _shuffle.value = !_shuffle.value }

    fun cycleRepeat() {
        _repeat.value = when (_repeat.value) {
            Repeat.Off -> Repeat.All
            Repeat.All -> Repeat.One
            Repeat.One -> Repeat.Off
        }
    }

    fun enqueue(song: Song) {
        if (_queue.value.isEmpty()) play(song) else _queue.value = _queue.value + song
    }

    fun playNext(song: Song) {
        val q = _queue.value
        if (q.isEmpty()) return play(song)
        val at = (_index.value + 1).coerceAtMost(q.size)
        _queue.value = q.toMutableList().apply { add(at, song) }
    }

    fun removeAt(i: Int) {
        val q = _queue.value
        if (i !in q.indices || i == _index.value) return
        _queue.value = q.toMutableList().apply { removeAt(i) }
        if (i < _index.value) _index.value = _index.value - 1
    }

    fun clearQueue() {
        val now = _current.value
        _queue.value = listOfNotNull(now)
        _index.value = if (now != null) 0 else -1
    }
}
