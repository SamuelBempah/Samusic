package com.samusic.desktop.auth

import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.innertube.Innertube
import com.samusic.app.data.model.Account as Profile
import com.samusic.app.data.model.AccountChannel
import com.samusic.app.data.model.LibraryPage
import com.samusic.app.data.model.LikeStatus
import com.samusic.app.data.model.Song
import com.samusic.desktop.AppDirs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** The signed-in YouTube Music session, if any. */
object Account {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val file get() = File(AppDirs.home, "session.txt")

    val signedIn = MutableStateFlow(false)
    val profile = MutableStateFlow<Profile?>(null)
    val library = MutableStateFlow<LibraryPage?>(null)
    val channels = MutableStateFlow<List<AccountChannel>>(emptyList())
    /** True while the "which profile" chooser is open. */
    val choosing = MutableStateFlow(false)
    val activeKey = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    /** Restores a saved session at launch. */
    fun restore() {
        val lines = runCatching { file.readLines() }.getOrNull().orEmpty()
        val c = lines.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return
        Innertube.cookie = c
        val page = lines.getOrNull(1)?.takeIf { it.isNotBlank() }
        val sync = lines.getOrNull(2)?.takeIf { it.isNotBlank() }
        if (page != null || sync != null) {
            Innertube.adoptSessionScope(page, sync, "0", null, null, true)
            activeKey.value = page ?: sync
        }
        signedIn.value = true
        refresh()
    }

    fun refresh() {
        scope.launch {
            YtMusicRepository.account().onSuccess { profile.value = it }
            YtMusicRepository.library().onSuccess { library.value = it }
            com.samusic.desktop.data.Playlists.refresh()
        }
    }

    fun signIn() {
        if (busy.value) return
        busy.value = true
        message.value = "Opening your browser…"
        scope.launch {
            val r = runCatching { BrowserLogin.run { message.value = it } }
            busy.value = false
            r.onSuccess { cookie ->
                runCatching { file.writeText(cookie) }
                Innertube.cookie = cookie
                com.samusic.app.data.innertube.Innertube.selectChannel(null, null)
                com.samusic.app.data.innertube.StreamResolver.onSessionChanged()
                signedIn.value = true
                message.value = null
                activeKey.value = null
                com.samusic.desktop.data.Feed.forgetAll()
                refresh()
                openChooser()
            }.onFailure { message.value = it.message ?: "Sign-in didn't finish" }
        }
    }

    /** Loads the profiles this login can act as and, when there is a choice, asks which. */
    fun openChooser(force: Boolean = false) {
        scope.launch {
            val list = YtMusicRepository.accountChannels().getOrNull().orEmpty()
            channels.value = list
            if (list.size > 1 || (force && list.isNotEmpty())) choosing.value = true
        }
    }

    fun choose(c: AccountChannel) {
        val cookie = Innertube.cookie ?: return
        Innertube.adoptSessionScope(c.pageId, c.dataSyncId, "0", null, null, true)
        activeKey.value = c.key
        runCatching { file.writeText(listOf(cookie, c.pageId.orEmpty(), c.dataSyncId.orEmpty()).joinToString("\n")) }
        choosing.value = false
        profile.value = null
        library.value = null
        com.samusic.app.data.innertube.StreamResolver.onSessionChanged()
        com.samusic.desktop.data.Feed.forgetAll()
        refresh()
    }

    fun signOut() {
        Innertube.cookie = null
        runCatching { file.delete() }
        signedIn.value = false
        profile.value = null
        library.value = null
        channels.value = emptyList()
        activeKey.value = null
        com.samusic.app.data.innertube.Innertube.selectChannel(null, null)
        com.samusic.app.data.innertube.StreamResolver.onSessionChanged()
        com.samusic.desktop.data.Feed.forgetAll()
        com.samusic.desktop.data.Playlists.clear()
    }

    /** Mirrors a like to YouTube when signed in. */
    fun rate(song: Song, like: Boolean) {
        if (!signedIn.value) return
        scope.launch { YtMusicRepository.rate(song.videoId, if (like) LikeStatus.LIKE else LikeStatus.INDIFFERENT) }
    }
}
