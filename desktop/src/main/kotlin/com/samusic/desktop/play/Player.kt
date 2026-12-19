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
import kotlinx.coroutines.async
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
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
    private val engine = AudioEngine(onEnded = { scope.launch { advance(auto = true) } }, onFailed = ::engineFailed)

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
    fun setBoost(db: Double) = engine.setBoost(db)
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
        retried = false
        resumeAt = null
        Library.recent.push(song)
        Stash.note(song)
        loadJob?.cancel()
        loadJob = scope.launch { open(song, fresh = false) }
        prefetchNext()
    }

    /** Whether the current song has already been given its second chance. */
    @Volatile private var retried = false

    /**
     * Gets [song] playing: from disk if it's saved, otherwise streamed. The network is never ruled out in
     * advance — if it really is down, the lookup fails and says so.
     */
    private suspend fun open(song: Song, fresh: Boolean, startMs: Long = 0L) {
        val began = System.currentTimeMillis()
        try {
            val downloaded = com.samusic.desktop.data.Downloads.file(song.videoId)
            if (downloaded != null || Stash.has(song.videoId)) {
                _loading.value = false
                engine.load((downloaded ?: Stash.file(song.videoId)).toURI().toString(), startMs = startMs)
                return
            }
            if (fresh) forget(song.videoId)
            val stream = kotlinx.coroutines.withTimeoutOrNull(60_000) { resolve(song.videoId, robust = fresh) }
                ?: error(if (Stash.offline.value) "No connection" else "YouTube took too long to answer")
            if (_current.value?.videoId != song.videoId) return
            _loading.value = false
            PlayLog.add("${song.videoId} stream ready ${System.currentTimeMillis() - began} ms after tap")
            if (fresh) {
                // The streaming route stumbled once; take the song whole to disk and play that, which can't stall.
                val tmp = java.io.File(com.samusic.desktop.AppDirs.cache, "play-${song.videoId}.m4a")
                withContext(Dispatchers.IO) { Fetch.toFile(stream.url, stream.headers, tmp) }
                if (_current.value?.videoId != song.videoId) return
                engine.load(tmp.toURI().toString(), startMs = startMs)
            } else {
                engine.load(StreamProxy.serve(stream.url, stream.headers, "m4a"), startMs = startMs)
            }
            failures = 0
            Stash.offer(song, stream.url, stream.headers)
            prefetchNext()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TrackLog.w("Player", "couldn't open ${song.videoId}: ${e.message}")
            _loading.value = false
            failed(friendly(e))
        }
    }

    private fun friendly(e: Exception): String {
        val m = e.message.orEmpty()
        return when {
            e is java.net.UnknownHostException || e is java.net.SocketTimeoutException || e is java.net.ConnectException || "No connection" in m ->
                "Can't reach YouTube — check your connection"
            m.isBlank() || m == "null" -> "Couldn't play this one"
            else -> m.take(120)
        }
    }

    /** The decoder gave up on the streamed song: once, retry with a fresh address saved whole to disk. */
    private fun engineFailed(message: String) {
        val song = _current.value ?: return
        if (!retried && !Stash.has(song.videoId) && com.samusic.desktop.data.Downloads.file(song.videoId) == null) {
            retried = true
            _loading.value = true
            loadJob?.cancel()
            loadJob = scope.launch { open(song, fresh = true) }
        } else {
            failed(message)
        }
    }

    /** A playable stream: its address and the headers a fetch of it must wear. */
    class Resolved(val url: String, val headers: Map<String, String>)

    private val streams = LinkedHashMap<String, Pair<Resolved, Long>>()
    private val pending = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Resolved>>()

    suspend fun streamFor(videoId: String): Resolved = resolve(videoId)

    /**
     * The stream for [videoId], as AAC (what JavaFX can decode). Goes through the same walk the phone
     * uses for downloads: several YouTube clients, each proven with a real read, then a page-scrape
     * fallback. Two callers asking for one song share one walk.
     */
    private suspend fun resolve(videoId: String, robust: Boolean = false): Resolved {
        synchronized(streams) {
            streams[videoId]?.takeIf { System.currentTimeMillis() - it.second < 1_800_000 }?.let { return it.first }
        }
        val walk = pending.getOrPut(videoId) {
            scope.async {
                try {
                    val t0 = System.currentTimeMillis()
                    suspend fun careful(): Resolved {
                        val s = com.samusic.app.data.innertube.StreamResolver.resolveForDownload(videoId, maxKbps = 256, requireM4a = true)
                        return Resolved(s.url, com.samusic.app.data.innertube.StreamResolver.mediaHeadersFor(s.url))
                    }
                    suspend fun quick(): Resolved? = runCatching {
                        com.samusic.app.data.innertube.InnerTubeXResolver.extract(videoId, maxKbps = 256, requireM4a = true)
                    }.getOrNull()?.let { Resolved(it.url, it.headers) }
                    val got = if (robust) {
                        careful().also { PlayLog.add("$videoId careful lookup ${System.currentTimeMillis() - t0} ms") }
                    } else kotlinx.coroutines.coroutineScope {
                        // The quick lookup (one ask) and the careful one (every client proven, then a page scrape)
                        // run as a race: the careful one only starts if the quick one hasn't answered in 2.5 s.
                        val fast = async { quick() }
                        val slow = async { kotlinx.coroutines.delay(2_500); careful() }
                        val first = kotlinx.coroutines.selects.select<Resolved?> {
                            fast.onAwait { it }
                            slow.onAwait { it }
                        }
                        val won = first ?: runCatching { if (fast.isCompleted) slow.await() else fast.await() ?: slow.await() }.getOrThrow()
                        fast.cancel(); slow.cancel()
                        PlayLog.add("$videoId lookup ${System.currentTimeMillis() - t0} ms (${if (first != null && fast.isCompleted && !fast.isCancelled) "quick" else "careful"})")
                        won
                    }
                    got
                } finally {
                    pending.remove(videoId)
                }
            }
        }
        val got = walk.await()
        synchronized(streams) {
            streams[videoId] = got to System.currentTimeMillis()
            while (streams.size > 12) streams.remove(streams.keys.first())
        }
        return got
    }

    fun forget(videoId: String) { synchronized(streams) { streams.remove(videoId) } }

    /** Looks a song's stream address up ahead of time (a hover, the queue): pressing play is then instant. */
    fun warm(videoId: String) {
        if (videoId.startsWith("demo") || Stash.has(videoId) || com.samusic.desktop.data.Downloads.has(videoId)) return
        scope.launch { runCatching { resolve(videoId) } }
    }

    /** Opens the next songs' stream addresses ahead of time, so the change is instant. */
    private fun prefetchNext() {
        peekNext()?.let { warm(it.videoId) }
        val q = _queue.value
        val i = _index.value
        if (!_shuffle.value) q.getOrNull(i + 2)?.let { warm(it.videoId) }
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

    // ---- picking up where you left off ----------------------------------------------------------

    @Volatile private var resumeAt: Long? = null

    /** Puts back the queue, song and position from last time, paused; the first Play continues from there. */
    fun restore() {
        val q = com.samusic.desktop.data.decodeSongs(com.samusic.desktop.data.Prefs.str("resume.queue", ""))
        val i = com.samusic.desktop.data.Prefs.int("resume.index", 0)
        if (q.isEmpty() || i !in q.indices) return
        _queue.value = q; _index.value = i; _current.value = q[i]
        resumeAt = com.samusic.desktop.data.Prefs.str("resume.pos", "0").toLongOrNull() ?: 0L
        scope.launch {
            var lastKey = ""
            while (true) {
                kotlinx.coroutines.delay(5000)
                val song = _current.value ?: continue
                val key = "${song.videoId}:${_queue.value.size}"
                if (key != lastKey) { lastKey = key; com.samusic.desktop.data.Prefs.setStr("resume.queue", com.samusic.desktop.data.encodeSongs(_queue.value.take(300))); com.samusic.desktop.data.Prefs.setInt("resume.index", _index.value) }
                if (engine.playing.value) com.samusic.desktop.data.Prefs.setStr("resume.pos", engine.positionMs.value.toString())
            }
        }
    }

    fun toggle() {
        val back = resumeAt
        val now = _current.value
        if (back != null && now != null) {
            resumeAt = null
            _loading.value = true
            loadJob?.cancel()
            loadJob = scope.launch { open(now, fresh = false, startMs = back) }
            return
        }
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
