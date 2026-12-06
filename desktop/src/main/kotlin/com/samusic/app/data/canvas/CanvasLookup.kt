package com.samusic.app.data.canvas

import com.samusic.app.data.model.Song
import java.util.concurrent.ConcurrentHashMap

/**
 * The animated cover for a song, from the providers that need no account:
 * Apple Music, Tidal and the community index. Asked once per song, misses included.
 */
object CanvasLookup {
    private val answers = ConcurrentHashMap<String, Optional>()

    private class Optional(val art: CanvasArtwork?)

    suspend fun canvasFor(song: Song): CanvasArtwork? {
        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) return null
        answers[song.videoId]?.let { return it.art }
        val album = song.albumName
        val sources: List<suspend () -> CanvasArtwork?> = listOf(
            { AppleMusicCanvas.search(title, artist, album) },
            { TidalCanvas.search(title, artist, album) },
            { CommunityCanvas.search(title, artist, album) },
        )
        var found: CanvasArtwork? = null
        for (source in sources) {
            val hit = runCatching { source() }.getOrNull() ?: continue
            if (hit.matches(title, artist, album)) { found = hit; break }
        }
        answers[song.videoId] = Optional(found)
        return found
    }

    private fun String.cleaned(): String = replace(NOISE, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { this }

    private val NOISE = Regex(
        """\((?:from|official|lyrical|video|audio)[^)]*\)|\[[^]]*]|""" +
            """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
        RegexOption.IGNORE_CASE,
    )
}
