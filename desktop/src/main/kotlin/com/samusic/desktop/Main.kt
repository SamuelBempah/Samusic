package com.samusic.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.samusic.desktop.data.Feed
import com.samusic.desktop.data.Prefs
import com.samusic.desktop.data.Settings
import com.samusic.desktop.play.Player
import com.samusic.desktop.ui.App
import com.samusic.desktop.ui.Nav
import com.samusic.desktop.ui.Route
import com.samusic.desktop.ui.SamusicTheme
import com.samusic.desktop.update.Updater
import okio.Path.Companion.toOkioPath

private fun smoke(file: String) = kotlinx.coroutines.runBlocking {
    val v = com.samusic.desktop.play.VideoFrames(width = 1080, height = 1080)
    v.load(com.samusic.desktop.play.StreamProxy.serve("http://127.0.0.1:8765/$file", emptyMap(), "mp4"), 0L, true) { println("SMOKE failed: $it") }
    kotlinx.coroutines.delay(5000)
    val f = v.frame.value
    println("SMOKE $file frame=${f?.width}x${f?.height} aspect=${v.aspect.value}")
    System.exit(0)
}

/** Plays [url] through the stream proxy and the real audio engine, and reports what happened (a developer check). */
private fun audioSmoke(url: String) = kotlinx.coroutines.runBlocking {
    var failed: String? = null
    var ended = false
    val e = com.samusic.desktop.play.AudioEngine(onEnded = { ended = true }, onFailed = { failed = it })
    e.load(com.samusic.desktop.play.StreamProxy.serve(url, emptyMap(), "m4a"))
    kotlinx.coroutines.delay(4000)
    println("AUDIO duration=${e.durationMs.value} pos=${e.positionMs.value} playing=${e.playing.value} failed=$failed")
    e.seek(15000); kotlinx.coroutines.delay(1500)
    println("AUDIO after seek pos=${e.positionMs.value} playing=${e.playing.value} failed=$failed")
    kotlinx.coroutines.delay(6000)
    println("AUDIO ended=$ended pos=${e.positionMs.value} failed=$failed")
    System.exit(0)
}

fun main(args: Array<String>) {
    args.indexOf("--audio-smoke").takeIf { it >= 0 }?.let { return audioSmoke(args[it + 1]) }
    args.indexOf("--smoke").takeIf { it >= 0 }?.let { return smoke(args[it + 1]) }
    if (System.getProperty("os.name").contains("Windows") && System.getProperty("skiko.renderApi") == null) System.setProperty("skiko.renderApi", "DIRECT3D")
    Feed.demo = "--demo" in args
    if ("--stage" in args) Nav.stageOpen = true
    if ("--settings" in args) Nav.go(Route.Settings)
    if ("--eq" in args) Nav.go(Route.Equalizer)
    if (!Feed.demo) Boot.init()
    if (!Feed.demo) com.samusic.desktop.auth.Account.restore()
    if (!Feed.demo) Player.restore()
    com.samusic.desktop.data.Stats.start()
    com.samusic.desktop.data.Stash.start()
    com.samusic.desktop.data.Downloads.start()
    com.samusic.desktop.data.Sound.apply()
    com.samusic.desktop.ui.Ink.Ember = androidx.compose.ui.graphics.Color(com.samusic.desktop.data.Accent.entries[com.samusic.desktop.data.Prefs.int("accent", 0).coerceIn(0, 3)].color)
    Updater.check()
    // Covers are cached on disk, so a page you've seen draws at once the next time, and the next launch.
    coil3.SingletonImageLoader.setSafe { ctx ->
        coil3.ImageLoader.Builder(ctx)
            .memoryCache { coil3.memory.MemoryCache.Builder().maxSizePercent(ctx, 0.25).build() }
            .diskCache { coil3.disk.DiskCache.Builder().directory(java.io.File(AppDirs.cache, "images").toOkioPath()).maxSizeBytes(200L * 1024 * 1024).build() }
            .build()
    }
    application {
        val windowState = androidx.compose.runtime.remember { restoredWindow() }
        androidx.compose.runtime.LaunchedEffect(windowState) {
            androidx.compose.runtime.snapshotFlow { Triple(windowState.placement, windowState.position, windowState.size) }.collect { (pl, pos, size) ->
                Prefs.setStr("win.placement", pl.name)
                if (pl == androidx.compose.ui.window.WindowPlacement.Floating && pos is androidx.compose.ui.window.WindowPosition.Absolute) {
                    Prefs.setStr("win.x", pos.x.value.toInt().toString()); Prefs.setStr("win.y", pos.y.value.toInt().toString())
                    Prefs.setStr("win.w", size.width.value.toInt().toString()); Prefs.setStr("win.h", size.height.value.toInt().toString())
                }
            }
        }
        // While Samusic is minimised, a small player floats in the corner (until it is hidden or the window returns).
        val songNow by Player.current.collectAsState()
        var miniHidden by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(windowState.isMinimized) { if (!windowState.isMinimized) miniHidden = false }
        if (windowState.isMinimized && songNow != null && !miniHidden) {
            com.samusic.desktop.ui.MiniPlayerWindow(onRestore = { windowState.isMinimized = false }, onClose = { miniHidden = true })
        }
        Window(
            onCloseRequest = ::exitApplication, title = "Samusic", icon = androidx.compose.ui.res.painterResource("icon.png"),
            state = windowState,
            onPreviewKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) false else when {
                    e.key == Key.Escape && Nav.stageOpen -> { Nav.stageOpen = false; true }
                    e.isCtrlPressed && e.key == Key.K -> { Nav.go(Route.Search()); true }
                    e.isCtrlPressed && e.key == Key.DirectionRight -> { Player.next(); true }
                    e.isCtrlPressed && e.key == Key.DirectionLeft -> { Player.previous(); true }
                    e.key == Key.DirectionRight && Nav.current !is Route.Search && !e.isCtrlPressed -> { Player.seek(Player.positionMs.value + 5000); true }
                    e.key == Key.DirectionLeft && Nav.current !is Route.Search && !e.isCtrlPressed -> { Player.seek(Player.positionMs.value - 5000); true }
                    e.key == Key.DirectionUp && Nav.current !is Route.Search -> { Player.setVolume((Settings.volume.value + 0.05f).coerceAtMost(1f)); true }
                    e.key == Key.DirectionDown && Nav.current !is Route.Search -> { Player.setVolume((Settings.volume.value - 0.05f).coerceAtLeast(0f)); true }
                    e.key == Key.MediaPlayPause || (e.key == Key.Spacebar && Nav.current !is Route.Search) -> { Player.toggle(); true }
                    else -> false
                }
            },
        ) {
            androidx.compose.runtime.LaunchedEffect(Unit) { com.samusic.desktop.play.TaskbarControls.install(window) }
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


/** Where the window was left: maximized unless it was last a smaller window, and never off the screen. */
private fun restoredWindow(): androidx.compose.ui.window.WindowState {
    val placement = runCatching { androidx.compose.ui.window.WindowPlacement.valueOf(Prefs.str("win.placement", "Maximized")) }
        .getOrDefault(androidx.compose.ui.window.WindowPlacement.Maximized)
    val b = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val w = Prefs.int("win.w", 1360).coerceIn(900, b.width)
    val h = Prefs.int("win.h", 860).coerceIn(600, b.height)
    val x = Prefs.int("win.x", Int.MIN_VALUE)
    val y = Prefs.int("win.y", Int.MIN_VALUE)
    val onScreen = x != Int.MIN_VALUE && y != Int.MIN_VALUE && x >= b.x - 50 && y >= b.y - 10 && x + 200 <= b.x + b.width && y + 100 <= b.y + b.height
    return androidx.compose.ui.window.WindowState(
        placement = if (placement == androidx.compose.ui.window.WindowPlacement.Fullscreen) placement else placement,
        position = if (onScreen) androidx.compose.ui.window.WindowPosition(x.dp, y.dp) else androidx.compose.ui.window.WindowPosition.Aligned(Alignment.Center),
        size = DpSize(w.dp, h.dp),
    )
}
