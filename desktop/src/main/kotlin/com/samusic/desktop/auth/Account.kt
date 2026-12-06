package com.samusic.desktop.auth

import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.innertube.Innertube
import com.samusic.app.data.model.Account as Profile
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
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    /** Restores a saved session at launch. */
    fun restore() {
        val c = runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        Innertube.cookie = c
        signedIn.value = true
        refresh()
    }

    fun refresh() {
        scope.launch {
            YtMusicRepository.account().onSuccess { profile.value = it }
            YtMusicRepository.library().onSuccess { library.value = it }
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
                signedIn.value = true
                message.value = null
                refresh()
            }.onFailure { message.value = it.message ?: "Sign-in didn't finish" }
        }
    }

    fun signOut() {
        Innertube.cookie = null
        runCatching { file.delete() }
        signedIn.value = false
        profile.value = null
        library.value = null
    }

    /** Mirrors a like to YouTube when signed in. */
    fun rate(song: Song, like: Boolean) {
        if (!signedIn.value) return
        scope.launch { YtMusicRepository.rate(song.videoId, if (like) LikeStatus.LIKE else LikeStatus.INDIFFERENT) }
    }
}
