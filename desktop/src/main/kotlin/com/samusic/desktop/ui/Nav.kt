package com.samusic.desktop.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.samusic.app.data.model.BrowseType

sealed interface Route {
    data object Home : Route
    data class Search(val query: String = "") : Route
    data object Explore : Route
    data object Settings : Route
    data object Stash : Route
    data object Downloads : Route
    data object Equalizer : Route
    data class Mood(val title: String, val browseId: String, val params: String?) : Route
    data class Library(val tab: Int = 0) : Route
    data class Detail(val browseId: String, val title: String, val subtitle: String, val cover: String?, val type: BrowseType) : Route
}

/** Where the app is, with a back stack. */
object Nav {
    val stack = mutableStateListOf<Route>(Route.Home)
    val current: Route get() = stack.last()

    var queueOpen by mutableStateOf(false)
    var stageOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var pickFor by mutableStateOf<com.samusic.app.data.model.Song?>(null)

    /** Top-level tabs replace the stack; detail pages push onto it. */
    fun go(route: Route) {
        if (route is Route.Detail) {
            stack += route
        } else {
            stack.clear()
            stack += route
        }
    }

    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val canGoBack: Boolean get() = stack.size > 1
}
