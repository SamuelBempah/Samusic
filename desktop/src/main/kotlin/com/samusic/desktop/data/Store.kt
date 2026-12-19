package com.samusic.desktop.data

import com.samusic.app.data.model.Song
import com.samusic.desktop.AppDirs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

private val lenient = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** A song, reduced to what the desktop keeps between runs. */
@Serializable
private data class Stored(
    val id: String,
    val t: String = "",
    val a: String = "",
    val img: String? = null,
    val d: String? = null,
    val al: String? = null,
    val alid: String? = null,
    val arid: String? = null,
    val v: Boolean = false,
)

private fun Song.stored() = Stored(videoId, title, artist, thumbnailUrl, durationText, albumName, albumId, artistId, isVideo)

private fun Stored.song() = Song(
    videoId = id, title = t, artist = a, thumbnailUrl = img, durationText = d,
    albumName = al, albumId = alid, artistId = arid, isVideo = v,
)

/** A list of songs kept in a JSON file: liked songs, recent plays. */
class SongList(name: String, private val max: Int = 500) {
    private val file = File(AppDirs.home, "$name.json")
    private val _songs = MutableStateFlow(load())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private fun load(): List<Song> = runCatching {
        lenient.decodeFromString<List<Stored>>(file.readText()).map { it.song() }
    }.getOrDefault(emptyList())

    private fun save() {
        runCatching { file.writeText(lenient.encodeToString(_songs.value.map { it.stored() })) }
    }

    fun contains(videoId: String) = _songs.value.any { it.videoId == videoId }

    /** Puts [song] at the front, once. */
    fun push(song: Song) {
        _songs.value = (listOf(song) + _songs.value.filterNot { it.videoId == song.videoId }).take(max)
        save()
    }

    fun toggle(song: Song) {
        if (contains(song.videoId)) remove(song.videoId) else push(song)
    }

    fun remove(videoId: String) {
        _songs.value = _songs.value.filterNot { it.videoId == videoId }
        save()
    }
}

/** The desktop's own settings, kept in one small JSON file. */
object Settings {
    private val file = File(AppDirs.home, "settings.json")
    private val values: MutableMap<String, kotlinx.serialization.json.JsonElement> =
        runCatching { lenient.parseToJsonElement(file.readText()).jsonObject.toMutableMap() }
            .getOrDefault(mutableMapOf())

    private fun flow(key: String, default: Boolean) =
        MutableStateFlow(values[key]?.jsonPrimitive?.booleanOrNull ?: default)

    val videoBackdrop = flow("videoBackdrop", true)
    val animatedCanvas = flow("animatedCanvas", true)
    val autoplay = flow("autoplay", true)
    val checkUpdates = flow("checkUpdates", true)
    val trackBanner = flow("trackBanner", true)
    val nightTint = flow("nightTint", false)
    val breakReminder = flow("breakReminder", false)
    val streakFreeze = flow("streakFreeze", true)
    val loudBoost = flow("loudBoost", true)
    val volume = MutableStateFlow(values["volume"]?.jsonPrimitive?.floatOrNull ?: 1f)

    fun set(flow: MutableStateFlow<Boolean>, key: String, value: Boolean) {
        flow.value = value
        values[key] = JsonPrimitive(value)
        save()
    }

    fun setVolume(v: Float) {
        volume.value = v
        values["volume"] = JsonPrimitive(v)
        save()
    }

    private fun save() {
        runCatching { file.writeText(lenient.encodeToString(JsonObject.serializer(), JsonObject(values))) }
    }
}

object Library {
    val liked = SongList("liked")
    val recent = SongList("recent", max = 100)
}

/** Songs to and from a string, for keeping the queue between runs. */
fun encodeSongs(list: List<Song>): String = lenient.encodeToString(list.map { it.stored() })
fun decodeSongs(text: String): List<Song> = runCatching { lenient.decodeFromString<List<Stored>>(text).map { it.song() } }.getOrDefault(emptyList())
