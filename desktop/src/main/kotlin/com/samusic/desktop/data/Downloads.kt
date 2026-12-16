package com.samusic.desktop.data

import com.samusic.app.data.Http
import com.samusic.app.data.model.Song
import com.samusic.desktop.AppDirs
import com.samusic.desktop.play.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

/**
 * Downloads: songs kept as ordinary .m4a files in Music/Samusic (a folder per playlist or album when a whole
 * one is downloaded), listed on the Downloads page and played from disk with no connection.
 */
object Downloads {
    @Serializable private data class Entry(val id: String, val t: String, val a: String, val al: String? = null, val d: String? = null, val file: String, val cover: String? = null, val folder: String? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val index = File(AppDirs.home, "downloads.json")
    private val covers = File(AppDirs.home, "download-covers").apply { mkdirs() }
    private val queue = Channel<Pair<Song, String?>>(Channel.UNLIMITED)

    val root: File by lazy {
        val music = File(System.getProperty("user.home"), "Music")
        File(if (music.isDirectory || music.mkdirs()) music else AppDirs.home, "Samusic").apply { mkdirs() }
    }

    /** Downloaded songs, newest first. */
    val songs = MutableStateFlow<List<Song>>(emptyList())
    /** Downloaded songs grouped by the playlist or album they were downloaded with (null = single songs). */
    val groups = MutableStateFlow<List<Pair<String?, List<Song>>>>(emptyList())
    /** Songs queued or downloading, with how far along each is (0..1). */
    val active = MutableStateFlow<Map<String, Float>>(emptyMap())

    fun has(id: String) = file(id) != null
    fun file(id: String): File? = entries().firstOrNull { it.id == id }?.let { File(it.file) }?.takeIf { it.isFile && it.length() > 0 }

    private fun entries(): List<Entry> = runCatching { json.decodeFromString<List<Entry>>(index.readText()) }.getOrDefault(emptyList())
    private fun write(list: List<Entry>) { index.writeText(json.encodeToString(list)); publish(list) }
    private fun publish(list: List<Entry> = entries()) {
        fun song(it: Entry) = Song(it.id, it.t, it.a, it.cover?.takeIf { c -> File(c).exists() }?.let { c -> File(c).toURI().toString() }, durationText = it.d, albumName = it.al)
        val here = list.filter { File(it.file).isFile }
        songs.value = here.reversed().map(::song)
        // A playlist keeps the order it was downloaded in; single songs come newest first.
        groups.value = here.groupBy { it.folder }.map { (f, l) -> f to (if (f == null) l.reversed() else l).map(::song) }
            .sortedWith(compareBy({ it.first == null }, { it.first?.lowercase() }))
    }

    fun start() {
        publish()
        repeat(3) { scope.launch { for ((song, folder) in queue) run(song, folder) } }
    }

    /** Queues [song]; [folder] files it under that playlist or album's own folder. */
    fun download(song: Song, folder: String? = null) {
        if (has(song.videoId) || song.videoId in active.value) return
        active.value = active.value + (song.videoId to 0f)
        queue.trySend(song to folder)
    }

    fun downloadAll(songs: List<Song>, folder: String?, label: String) {
        val todo = songs.filter { !has(it.videoId) && it.videoId !in active.value }
        if (todo.isEmpty()) { Playlists.say("Everything in ${label} is already downloaded"); return }
        Playlists.say("Downloading ${todo.size} song${if (todo.size == 1) "" else "s"} from ${label}")
        todo.forEach { download(it, folder) }
    }

    fun delete(id: String) {
        val all = entries()
        all.filter { it.id == id }.forEach { File(it.file).delete(); it.cover?.let { c -> File(c).delete() } }
        write(all.filter { it.id != id })
    }

    private fun clean(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trim('.').take(90).ifBlank { "Song" }

    private suspend fun run(song: Song, folder: String?) {
        kotlinx.coroutines.withTimeoutOrNull(12 * 60_000L) { runOne(song, folder) }
            ?: run { active.value = active.value - song.videoId; Playlists.say("Timed out downloading “${song.title}”") }
    }

    private suspend fun runOne(song: Song, folder: String?) {
        val dir = (if (folder == null) root else File(root, clean(folder))).apply { mkdirs() }
        val dest = File(dir, "${clean(song.artist)} - ${clean(song.title)}.m4a").let { if (it.exists()) File(dir, "${it.nameWithoutExtension} (${song.videoId.take(4)}).m4a") else it }
        val part = File(dir, dest.name + ".part")
        try {
            val saved = com.samusic.desktop.data.Stash.file(song.videoId)
            if (com.samusic.desktop.data.Stash.has(song.videoId)) {
                saved.copyTo(part, overwrite = true)
            } else {
                val stream = kotlinx.coroutines.withTimeoutOrNull(90_000) { Player.streamFor(song.videoId) } ?: error("no stream in time")
                fun req(from: Long, to: Long) = Request.Builder().url(stream.url).apply { stream.headers.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=$from-$to").build()
                var pos = 0L
                var total = -1L
                part.outputStream().use { out ->
                    while (total < 0 || pos < total) {
                        Http.client.newCall(req(pos, pos + 1_048_575)).execute().use { r ->
                            if (!r.isSuccessful) error("HTTP ${r.code}")
                            if (total < 0) total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: error("no length")
                            val b = r.body!!.bytes()
                            if (b.isEmpty()) error("empty")
                            out.write(b); pos += b.size
                            active.value = active.value + (song.videoId to (pos.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            part.renameTo(dest)
            val cover = song.thumbnailUrl?.let { u ->
                runCatching {
                    val f = File(covers, "${song.videoId}.jpg")
                    Http.client.newCall(Request.Builder().url(com.samusic.desktop.ui.sharp(u, 400)).build()).execute().use { r -> if (r.isSuccessful) f.writeBytes(r.body!!.bytes()) }
                    f.path.takeIf { f.exists() }
                }.getOrNull()
            }
            write(entries().filter { it.id != song.videoId } + Entry(song.videoId, song.title, song.artist, song.albumName, song.durationText, dest.path, cover, folder))
        } catch (e: Exception) {
            part.delete()
            Playlists.say("Couldn't download “${song.title}”")
        } finally {
            active.value = active.value - song.videoId
        }
    }
}
