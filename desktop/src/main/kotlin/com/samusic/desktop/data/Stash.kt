package com.samusic.desktop.data

import com.samusic.app.data.Http
import com.samusic.app.data.model.Song
import com.samusic.desktop.AppDirs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/**
 * The Offline Stash: songs saved on the PC as you listen, so they play with no connection even though
 * they were never downloaded on purpose. It is an ordinary playlist to the listener.
 */
object Stash {
    const val LIMIT_BYTES = 2L * 1024 * 1024 * 1024

    @Serializable private data class Entry(val id: String, val t: String, val a: String, val al: String? = null, val d: String? = null, val at: Long = 0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dir = File(AppDirs.cache, "stash").apply { mkdirs() }
    private val index = File(dir, "index.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val saving = HashSet<String>()

    val enabled = MutableStateFlow(Prefs.int("stash", 1) == 1)
    val offline = MutableStateFlow(false)
    val songs = MutableStateFlow<List<Song>>(emptyList())
    val bytes = MutableStateFlow(0L)

    fun file(id: String) = File(dir, "$id.m4a")
    fun cover(id: String) = File(dir, "$id.jpg")
    fun has(id: String) = file(id).let { it.isFile && it.length() > 0 }

    fun start() {
        reload()
        scope.launch {
            while (true) {
                val now = !online()
                if (now != offline.value) offline.value = now
                delay(3000)
            }
        }
    }

    private fun online() = runCatching { Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 1500); true } }.getOrDefault(false)

    fun setEnabled(on: Boolean) { enabled.value = on; Prefs.setInt("stash", if (on) 1 else 0) }

    private fun entries(): List<Entry> = runCatching { json.decodeFromString<List<Entry>>(index.readText()) }.getOrDefault(emptyList())

    private fun reload() {
        val e = entries().filter { has(it.id) }
        songs.value = e.sortedByDescending { it.at }.map { Song(it.id, it.t, it.a, cover(it.id).takeIf(File::exists)?.toURI()?.toString(), durationText = it.d, albumName = it.al) }
        bytes.value = dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clear() { dir.listFiles()?.forEach { it.delete() }; reload() }

    /** Saves [song]'s audio in the background, once, from the same signed address the player is using. */
    fun save(song: Song, url: String, headers: Map<String, String>) {
        if (!enabled.value || has(song.videoId)) return
        synchronized(saving) { if (!saving.add(song.videoId)) return }
        scope.launch {
            val part = File(dir, "${song.videoId}.part")
            try {
                fun req(from: Long, to: Long) = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=$from-$to").build()
                var pos = 0L
                var total = -1L
                part.outputStream().use { out ->
                    while (total < 0 || pos < total) {
                        Http.client.newCall(req(pos, pos + 1_048_575)).execute().use { r ->
                            if (!r.isSuccessful) error("HTTP ${r.code}")
                            if (total < 0) total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: error("no length")
                            val b = r.body!!.bytes()
                            out.write(b); pos += b.size
                            if (b.isEmpty()) error("empty")
                        }
                    }
                }
                part.renameTo(file(song.videoId))
                song.thumbnailUrl?.let { u ->
                    runCatching {
                        Http.client.newCall(Request.Builder().url(com.samusic.desktop.ui.sharp(u, 400)).build()).execute().use { r -> if (r.isSuccessful) cover(song.videoId).writeBytes(r.body!!.bytes()) }
                    }
                }
                val list = entries().filter { it.id != song.videoId } + Entry(song.videoId, song.title, song.artist, song.albumName, song.durationText, System.currentTimeMillis())
                index.writeText(json.encodeToString(list))
                trim()
                reload()
            } catch (_: Exception) {
                part.delete()
            } finally {
                synchronized(saving) { saving.remove(song.videoId) }
            }
        }
    }

    private fun trim() {
        var total = dir.listFiles()?.sumOf { it.length() } ?: 0L
        if (total <= LIMIT_BYTES) return
        val order = entries().sortedBy { it.at }
        for (e in order) {
            if (total <= LIMIT_BYTES * 0.9) break
            total -= file(e.id).length() + cover(e.id).length()
            file(e.id).delete(); cover(e.id).delete()
        }
        index.writeText(json.encodeToString(entries().filter { has(it.id) }))
    }
}
