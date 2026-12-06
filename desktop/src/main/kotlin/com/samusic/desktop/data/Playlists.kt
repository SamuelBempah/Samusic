package com.samusic.desktop.data

import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.model.PlaylistPrivacy
import com.samusic.app.data.model.Song
import com.samusic.app.data.model.UserPlaylist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The signed-in listener's own YouTube Music playlists. */
object Playlists {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val mine = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val notice = MutableStateFlow<String?>(null)

    fun refresh() = scope.launch { YtMusicRepository.userPlaylists().onSuccess { mine.value = it } }
    fun clear() { mine.value = emptyList() }

    private fun say(s: String) { notice.value = s; scope.launch { kotlinx.coroutines.delay(2600); if (notice.value == s) notice.value = null } }

    fun create(title: String, song: Song? = null) = scope.launch {
        YtMusicRepository.createPlaylist(title.trim(), PlaylistPrivacy.PRIVATE, listOfNotNull(song?.videoId))
            .onSuccess { say("Created “${title.trim()}”"); refresh() }.onFailure { say("Couldn't create the playlist") }
    }

    fun add(p: UserPlaylist, song: Song) = scope.launch {
        YtMusicRepository.addToPlaylist(p.playlistId, listOf(song.videoId)).onSuccess { say("Added to ${p.title}") }.onFailure { say("Couldn't add it") }
    }

    fun rename(p: UserPlaylist, title: String) = scope.launch { YtMusicRepository.renamePlaylist(p.playlistId, title.trim()).onSuccess { refresh() } }

    fun delete(p: UserPlaylist) = scope.launch { YtMusicRepository.deletePlaylist(p.playlistId).onSuccess { say("Deleted ${p.title}"); refresh() } }

    fun save(playlistId: String, saved: Boolean) = scope.launch {
        YtMusicRepository.setSaved(playlistId, saved).onSuccess { say(if (saved) "Saved to your library" else "Removed from your library") }.onFailure { say("Couldn't change your library") }
    }

    fun subscribe(channelId: String, on: Boolean) = scope.launch {
        YtMusicRepository.setSubscribed(channelId, on).onSuccess { say(if (on) "Subscribed" else "Unsubscribed") }.onFailure { say("Couldn't change the subscription") }
    }
}
