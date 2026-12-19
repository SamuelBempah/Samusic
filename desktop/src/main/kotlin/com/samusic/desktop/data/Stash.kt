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
 * they were never downloaded on purpose. It holds at most [MAX_SONGS] songs, and only ones you come back to:
 * played [REPEATS]+ times. A song that isn't repeated is replaced by one that is.
 */
object Stash {
    const val MAX_SONGS = 50
    const val REPEATS = 2

    @Serializable private data class Entry(val id: String, val t: String, val a: String, val al: String? = null, val d: String? = null, val at: Long = 0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dir = File(AppDirs.cache, "stash").apply { mkdirs() }
    private val index = File(dir, "index.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val saving = HashSet<String>()
    private val playsFile = File(dir, "plays.json")
    private val plays: MutableMap<String, Int> = runCatching { json.decodeFromString<Map<String, Int>>(playsFile.readText()).toMutableMap() }.getOrDefault(mutableMapOf())
    private class Open(val song: Song, val url: String, val headers: Map<String, String>)
    @Volatile private var open: Open? = null

    val enabled = MutableStateFlow(Prefs.int("stash", 1) == 1)
    val offline = MutableStateFlow(false)
    val songs = MutableStateFlow<List<Song>>(emptyList())
    val bytes = MutableStateFlow(0L)

    fun file(id: String) = File(dir, "$id.m4a")
    fun cover(id: String) = File(dir, "$id.jpg")
    fun has(id: String) = ids.value.contains(id)
    private val ids = MutableStateFlow<Set<String>>(emptySet())

    fun start() {
        synchronized(this) { prune() }
        reload()
        scope.launch {
            while (true) {
                // Two misses in a row before the app calls itself offline: one dropped packet isn't an outage.
                var now = !online()
                if (now) { delay(1500); now = !online() }
                if (now != offline.value) offline.value = now
                delay(if (now) 4000 else 15000)
            }
        }
    }

    /**
     * Whether the internet is reachable at all. Tries a few well-known hosts by name and by address, and
     * says "offline" only when every one fails, so a network that blocks one of them never looks offline.
     */
    private fun online(): Boolean = listOf("music.youtube.com" to 443, "www.google.com" to 443, "1.1.1.1" to 443, "8.8.8.8" to 53).any { (h, p) ->
        runCatching { Socket().use { it.connect(InetSocketAddress(h, p), 2500); true } }.getOrDefault(false)
    }

    fun setEnabled(on: Boolean) { enabled.value = on; Prefs.setInt("stash", if (on) 1 else 0) }

    @Volatile private var cached: List<Entry>? = null
    private fun entries(): List<Entry> = cached ?: runCatching { json.decodeFromString<List<Entry>>(index.readText()) }.getOrDefault(emptyList()).also { cached = it }
    private fun writeEntries(list: List<Entry>) { cached = list; runCatching { index.writeText(json.encodeToString(list)) } }

    private fun reload() {
        val e = entries().filter { has(it.id) }
        songs.value = e.sortedByDescending { it.at }.map { Song(it.id, it.t, it.a, cover(it.id).takeIf(File::exists)?.toURI()?.toString(), durationText = it.d, albumName = it.al) }
        ids.value = e.map { it.id }.toSet()
        bytes.value = dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clear() { dir.listFiles()?.filter { it.name != "plays.json" }?.forEach { it.delete() }; reload() }

    private fun worth(id: String) = (plays[id] ?: 0) >= REPEATS
    private fun score(e: Entry) = (plays[e.id] ?: 0) * 1000L

    /** Counts a play. Call once each time a song starts. */
    fun note(song: Song) {
        synchronized(this) {
            plays[song.videoId] = (plays[song.videoId] ?: 0) + 1
            if (plays.size > 2000) plays.entries.sortedBy { it.value }.take(500).forEach { plays.remove(it.key) }
            runCatching { playsFile.writeText(json.encodeToString<Map<String, Int>>(plays)) }
        }
    }

    /** The player has a stream for [song]: keep it if it has earned a place. */
    fun offer(song: Song, url: String, headers: Map<String, String>) {
        open = Open(song, url, headers)
        if (worth(song.videoId)) save(song, url, headers)
    }

    /** Drops songs that aren't repeated, then the weakest beyond [MAX_SONGS]. Returns true if anything went. */
    private fun prune(room: Int = 0): Boolean {
        val all = entries().filter { has(it.id) }
        val keep = all.filter { worth(it.id) }.sortedWith(compareByDescending<Entry> { score(it) }.thenByDescending { it.at }).take(MAX_SONGS - room)
        val ids = keep.map { it.id }.toSet()
        dir.listFiles()?.forEach { f ->
            val id = f.name.substringBefore('.')
            if (f.name != "plays.json" && f.name != "index.json" && !f.name.endsWith(".part") && id !in ids) f.delete()
        }
        writeEntries(keep)
        return keep.size < all.size
    }

    /** Saves [song]'s audio in the background, once, from the same signed address the player is using. */
    fun save(song: Song, url: String, headers: Map<String, String>) {
        if (!enabled.value || has(song.videoId) || !worth(song.videoId)) return
        synchronized(saving) { if (!saving.add(song.videoId)) return }
        scope.launch {
            val part = File(dir, "${song.videoId}.part")
            try {
                com.samusic.desktop.play.Fetch.toFile(url, headers, part)
                synchronized(this@Stash) { prune(room = 1) }
                part.renameTo(file(song.videoId))
                song.thumbnailUrl?.let { u ->
                    runCatching {
                        Http.client.newCall(Request.Builder().url(com.samusic.desktop.ui.sharp(u, 400)).build()).execute().use { r -> if (r.isSuccessful) cover(song.videoId).writeBytes(r.body!!.bytes()) }
                    }
                }
                val list = entries().filter { it.id != song.videoId } + Entry(song.videoId, song.title, song.artist, song.albumName, song.durationText, System.currentTimeMillis())
                writeEntries(list)
                reload()
            } catch (_: Exception) {
                part.delete()
            } finally {
                synchronized(saving) { saving.remove(song.videoId) }
            }
        }
    }
}
