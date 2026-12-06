package com.samusic.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.samusic.desktop.data.Feed
import com.samusic.desktop.play.Player
import com.samusic.desktop.ui.App
import com.samusic.desktop.ui.Nav
import com.samusic.desktop.ui.Route
import com.samusic.desktop.ui.SamusicTheme
import com.samusic.desktop.update.Updater

private fun smoke(file: String) = kotlinx.coroutines.runBlocking {
    val v = com.samusic.desktop.play.VideoFrames(width = 1080, height = 1080)
    v.load(com.samusic.desktop.play.StreamProxy.serve("http://127.0.0.1:8765/$file", emptyMap(), "mp4"), 0L, true) { println("SMOKE failed: $it") }
    kotlinx.coroutines.delay(5000)
    val f = v.frame.value
    println("SMOKE $file frame=${f?.width}x${f?.height} aspect=${v.aspect.value}")
    System.exit(0)
}

fun main(args: Array<String>) {
    args.indexOf("--smoke").takeIf { it >= 0 }?.let { return smoke(args[it + 1]) }
    Feed.demo = "--demo" in args
    if ("--stage" in args) Nav.stageOpen = true
    if ("--settings" in args) Nav.go(Route.Settings)
    if (!Feed.demo) Boot.init()
    if (!Feed.demo) com.samusic.desktop.auth.Account.restore()
    com.samusic.desktop.data.Stats.start()
    com.samusic.desktop.ui.Ink.Ember = androidx.compose.ui.graphics.Color(com.samusic.desktop.data.Accent.entries[com.samusic.desktop.data.Prefs.int("accent", 0).coerceIn(0, 3)].color)
    Updater.check()
    application {
        Window(
            onCloseRequest = ::exitApplication, title = "Samusic", icon = androidx.compose.ui.res.painterResource("icon.png"),
            state = rememberWindowState(size = DpSize(1360.dp, 860.dp)),
            onPreviewKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) false else when {
                    e.key == Key.Escape && Nav.stageOpen -> { Nav.stageOpen = false; true }
                    e.isCtrlPressed && e.key == Key.K -> { Nav.go(Route.Search()); true }
                    e.isCtrlPressed && e.key == Key.DirectionRight -> { Player.next(); true }
                    e.isCtrlPressed && e.key == Key.DirectionLeft -> { Player.previous(); true }
                    e.key == Key.MediaPlayPause || (e.key == Key.Spacebar && Nav.current !is Route.Search) -> { Player.toggle(); true }
                    else -> false
                }
            },
        ) {
            SamusicTheme {
                var splash by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    App()
                    if (splash) com.samusic.desktop.ui.Splash { splash = false }
                }
            }
        }
    }
}
