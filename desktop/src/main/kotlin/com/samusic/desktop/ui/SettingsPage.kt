package com.samusic.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.samusic.desktop.AppInfo
import com.samusic.desktop.auth.Account
import com.samusic.desktop.data.Accent
import com.samusic.desktop.data.Prefs
import com.samusic.desktop.data.Settings
import com.samusic.desktop.data.Stats
import com.samusic.desktop.play.Player
import com.samusic.desktop.update.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun SettingsPage() {
    SmoothColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = 12.dp, bottom = 150.dp)) {
        item {
            Text("Settings", style = MaterialTheme.typography.displaySmall, color = Ink.Text)
            Text("Make Samusic yours", style = MaterialTheme.typography.titleMedium, color = Ink.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 26.dp))
        }
        item { Group("Make it yours") { YoursRows() } }
        item { Group("Backdrop") {
            Switch2("Video backdrop", "Play the music video behind the player", Settings.videoBackdrop, "videoBackdrop")
            Switch2("Animated canvas", "Use looping canvas art when a song has one", Settings.animatedCanvas, "animatedCanvas")
        } }
        item { Group("Listening") {
            Switch2("Extra loud", "Adds 6 dB of loudness, for earbuds and quiet speakers (turn off if loud songs sound harsh)", Settings.loudBoost, "loudBoost") { com.samusic.desktop.data.Sound.applyBoost() }
            Switch2("Autoplay", "Keep playing similar songs when the queue ends", Settings.autoplay, "autoplay")
            Switch2("Track change banner", "A pill drops from the top whenever the song changes", Settings.trackBanner, "trackBanner")
            Switch2("Break reminder", "A gentle nudge after two hours of listening without a pause", Settings.breakReminder, "breakReminder")
            Switch2("Streak freeze", "One missed day a week won't break your streak", Settings.streakFreeze, "streakFreeze", after = { Stats.refresh() })
        } }
        item { Group("Look") {
            Switch2("Night tint", "A warm amber wash over the app, easier on the eyes after dark", Settings.nightTint, "nightTint")
        } }
        item { Group("Offline Stash") { StashRows() } }
        item { Group("Account") { AccountRows() } }
        item { Group("Keyboard") {
            Info("Space", "Play / pause")
            Info("Ctrl + K", "Search")
            Info("Ctrl + ← / →", "Previous / next song")
            Info("Esc", "Close the player")
        } }
        item { Group("Updates & about") { UpdateRows() } }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = Ink.Ember, letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp), modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.Surface).border(1.dp, Ink.Line, RoundedCornerShape(20.dp)).padding(horizontal = 22.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}

@Composable
private fun Row2(title: String, sub: String?, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 20.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink.Text)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
        }
        trailing()
    }
}

@Composable
private fun Switch2(title: String, sub: String, flow: MutableStateFlow<Boolean>, key: String, after: () -> Unit = {}) {
    val on by flow.collectAsState()
    Row2(title, sub) { Switch(on, { Settings.set(flow, key, it); after() }, colors = SwitchDefaults.colors(checkedTrackColor = Ink.Ember, checkedThumbColor = Color(0xFF1A0B02), uncheckedTrackColor = Ink.Raised, uncheckedThumbColor = Ink.Muted, uncheckedBorderColor = Ink.Line)) }
}

@Composable
private fun Info(k: String, v: String) = Row2(k, null) { Text(v, style = MaterialTheme.typography.bodyMedium, color = Ink.Muted) }

@Composable
private fun YoursRows() {
    var name by remember { mutableStateOf(Prefs.str("name", "")) }
    var accent by remember { mutableStateOf(Prefs.int("accent", 0)) }
    val goal by Stats.goalMinutes.collectAsState()
    Row2("Your name", "Shown in the greeting on Home") {
        androidx.compose.foundation.text.BasicTextField(
            name, { name = it.take(24); Prefs.setStr("name", name) }, singleLine = true,
            textStyle = MaterialTheme.typography.titleSmall.copy(color = Ink.Text), cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink.Ember),
            modifier = Modifier.widthIn(min = 200.dp).clip(RoundedCornerShape(12.dp)).background(Ink.Raised).padding(12.dp),
        )
    }
    Row2("Colour palette", "Pick Samusic's accent colour") {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Accent.entries.forEachIndexed { i, a ->
                val sc by androidx.compose.animation.core.animateFloatAsState(if (i == accent) 1.15f else 1f, androidx.compose.animation.core.spring(0.5f, 500f), label = "sw")
                Box(Modifier.size(34.dp).androidxScale(sc).clip(CircleShape).background(Color(a.color)).border(if (i == accent) 3.dp else 0.dp, Ink.Text, CircleShape).clickable { accent = i; Prefs.setInt("accent", i); Ink.Ember = Color(a.color) })
            }
        }
    }
    Row2("Daily listening goal", "Fills the ring on Home; hit it and the day counts") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(15, 30, 60, 120).forEach { Chip("$it min", it == goal) { Stats.setGoal(it) } } }
    }
}

private fun Modifier.androidxScale(s: Float) = this.then(Modifier.scale(s))

@Composable
private fun AccountRows() {
    val signedIn by Account.signedIn.collectAsState()
    val profile by Account.profile.collectAsState()
    val busy by Account.busy.collectAsState()
    val msg by Account.message.collectAsState()
    if (signedIn) {
        Row2(profile?.name ?: "Signed in", profile?.email ?: "YouTube Music") { Pill("Sign out", { Account.signOut() }) }
        Row2("Profile on this PC", "Use your own channel or a brand channel from this login") { Pill("Switch profile", { Account.openChooser(force = true) }) }
    }
    else Row2("Sign in to YouTube Music", msg ?: "Opens your browser; your password never touches Samusic") { Pill(if (busy) "Waiting…" else "Sign in", { Account.signIn() }, filled = true) }
}

@Composable
private fun UpdateRows() {
    val st by Updater.state.collectAsState()
    Switch2("Check for updates", "Look for a new Samusic on launch", Settings.checkUpdates, "checkUpdates")
    Row2("Samusic ${AppInfo.VERSION}", Updater.describe(st)) {
        val a = st as? Updater.State.Available
        if (a != null) Pill("Update to ${a.version}", { Updater.install(a) }, filled = true) else Pill("Check now", { Updater.check(force = true) })
    }
}

/** Warm amber wash, when asked for. */
@Composable
fun NightTint() {
    val on by Settings.nightTint.collectAsState()
    if (on) Box(Modifier.fillMaxSize().background(Color(0x22FF8A1F)))
}

/** After two hours of playing without a pause, a quiet nudge. */
@Composable
fun BreakReminder(modifier: Modifier) {
    val on by Settings.breakReminder.collectAsState()
    val playing by Player.playing.collectAsState()
    var seconds by remember { mutableStateOf(0) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(on, playing) {
        if (!on || !playing) { seconds = 0; return@LaunchedEffect }
        while (true) { delay(1000); seconds++; if (seconds == 7200) { show = true; delay(8000); show = false } }
    }
    AnimatedVisibility(show, modifier) {
        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.Raised).border(1.dp, Ink.Ember.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Two hours in — stretch, sip some water.", style = MaterialTheme.typography.titleSmall, color = Ink.Text)
        }
    }
}


@Composable
private fun StashRows() {
    val on by com.samusic.desktop.data.Stash.enabled.collectAsState()
    val bytes by com.samusic.desktop.data.Stash.bytes.collectAsState()
    val n by com.samusic.desktop.data.Stash.songs.collectAsState()
    Row2("Save songs as you listen", "Keeps songs you repeat on this PC so they work with no connection") { Switch(on, { com.samusic.desktop.data.Stash.setEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Ink.Ember, checkedThumbColor = Color(0xFF1A0B02), uncheckedTrackColor = Ink.Raised, uncheckedThumbColor = Ink.Muted, uncheckedBorderColor = Ink.Line)) }
    Row2("Downloads", "Saved as .m4a files in ${com.samusic.desktop.data.Downloads.root.path}") { Pill("Open folder", { runCatching { java.awt.Desktop.getDesktop().open(com.samusic.desktop.data.Downloads.root) } }) }
    Row2("${n.size} songs · ${"%.0f".format(bytes / 1048576.0)} MB", "Up to 50 songs; ones you don't come back to make room for ones you do") { Pill("Clear", { com.samusic.desktop.data.Stash.clear() }) }
}
