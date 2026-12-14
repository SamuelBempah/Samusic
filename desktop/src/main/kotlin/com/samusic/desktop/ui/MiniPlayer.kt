package com.samusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.samusic.desktop.play.Player

/**
 * A small always-on-top player in the corner of the screen, shown while Samusic is minimised:
 * the cover, what is playing, previous / play-pause / next, and a way back. Drag it anywhere.
 */
@Composable
fun MiniPlayerWindow(onRestore: () -> Unit, onClose: () -> Unit) {
    val b = remember { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    val size = DpSize(392.dp, 112.dp)
    val state = rememberWindowState(
        position = WindowPosition((b.x + b.width - 392 - 18).dp, (b.y + b.height - 112 - 18).dp),
        size = size,
    )
    Window(
        onCloseRequest = onClose, state = state, title = "Samusic mini player", undecorated = true, transparent = true,
        resizable = false, alwaysOnTop = true,
        icon = androidx.compose.ui.res.painterResource("icon.png"),
    ) {
        SamusicTheme {
            val song by Player.current.collectAsState()
            val playing by Player.playing.collectAsState()
            val pos by Player.positionMs.collectAsState()
            val dur by Player.durationMs.collectAsState()
            val density = androidx.compose.ui.platform.LocalDensity.current.density
            run {
                Box(Modifier.fillMaxSize().padding(6.dp).pointerInput(Unit) {
                    detectDragGestures { _, d -> window.setLocation(window.x + (d.x / density).toInt(), window.y + (d.y / density).toInt()) }
                }) {
                    Column(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Ink.Surface).border(1.dp, Ink.Ember.copy(alpha = if (playing) 0.55f else 0.2f), RoundedCornerShape(22.dp)),
                    ) {
                        Row(Modifier.weight(1f).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(song?.thumbnailUrl, Modifier.size(64.dp).clickable { onRestore() }, radius = 12.dp, px = 200)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(song?.title ?: "Nothing playing", style = MaterialTheme.typography.titleSmall, color = Ink.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song?.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconBtn(Icons.Rounded.SkipPrevious, "Previous", { Player.previous() }, size = 34.dp)
                                    Box(Modifier.size(38.dp).clip(CircleShape).background(Ink.Ember).clickable { Player.toggle() }, contentAlignment = Alignment.Center) {
                                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color(0xFF1A0B02), modifier = Modifier.size(24.dp))
                                    }
                                    IconBtn(Icons.Rounded.SkipNext, "Next", { Player.next() }, size = 34.dp)
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconBtn(Icons.Rounded.OpenInFull, "Open Samusic", onRestore, size = 32.dp)
                                IconBtn(Icons.Rounded.Close, "Hide", onClose, size = 32.dp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(3.dp).background(Ink.Line)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f).background(Ink.Ember))
                        }
                    }
                }
            }
        }
    }
}
