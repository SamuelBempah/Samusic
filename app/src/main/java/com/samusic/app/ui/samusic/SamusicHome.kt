package com.samusic.app.ui.samusic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.samusic.app.data.settings.AppSettings
import com.samusic.app.ui.theme.SamusicPalette
import com.samusic.app.ui.theme.SamusicSerif
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

/**
 * The top of Home: the greeting, today's listening in a line, and two chips —
 * the streak and the daily-goal ring. Tap either for the heatmap; hold the
 * greeting for "Make it yours".
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SamusicHomeHeader() {
    val stats by SamusicPrefs.stats.collectAsStateWithLifecycle()
    val name by SamusicPrefs.displayName.collectAsStateWithLifecycle()
    val goal by SamusicPrefs.goalMinutes.collectAsStateWithLifecycle()
    val offline by Stash.offline.collectAsStateWithLifecycle()
    var heatmap by remember { mutableStateOf(false) }
    var yours by remember { mutableStateOf(false) }
    var burst by remember { mutableIntStateOf(0) }
    val goalMet = stats.todaySeconds >= goal * 60

    // The day's goal, met: confetti, once.
    LaunchedEffect(goalMet) {
        if (goalMet && SamusicPrefs.consumeGoalCelebration()) {
            delay(400)
            burst++
        }
    }

    Box {
        Column(Modifier.padding(bottom = 10.dp)) {
            Box(Modifier.combinedClickable(onClick = {}, onLongClick = { yours = true })) {
                SamusicGreeting(name.ifBlank { SamusicPrefs.greetingName() })
            }
            Text(
                text = if (stats.todayMinutes == 0) {
                    "Press play — your day starts here."
                } else {
                    "${stats.todayMinutes} min listened today · goal $goal"
                },
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StreakChip(stats.streak) { heatmap = true }
                GoalChip(stats.todayMinutes, goal) { heatmap = true }
                DriveChip { DriveMode.open() }
                if (!offline) StashChip { Stash.openPage?.invoke() }
            }
        }
        ConfettiBurst(burst, Modifier.matchParentSize())
    }
    if (heatmap) HeatmapDialog(stats) { heatmap = false }
    if (yours) MakeItYoursDialog { yours = false }
}

@Composable
private fun chipModifier(onClick: () -> Unit): Modifier {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    return Modifier
        .clip(shape)
        .background(scheme.surfaceVariant)
        .border(1.dp, scheme.outline, shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp)
}

@Composable
private fun StreakChip(streak: Int, onClick: () -> Unit) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(streak) { shown.animateTo(streak.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    Row(chipModifier(onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(if (streak > 0) "🔥" else "✨", fontSize = 15.sp)
        Spacer(Modifier.size(6.dp))
        Text(
            text = "${shown.value.toInt()} day streak",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DriveChip(onClick: () -> Unit) {
    Row(chipModifier(onClick), verticalAlignment = Alignment.CenterVertically) {
        Text("🚗", fontSize = 15.sp)
        Spacer(Modifier.size(6.dp))
        Text("Drive", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun StashChip(onClick: () -> Unit) {
    val songs by Stash.songs.collectAsStateWithLifecycle()
    Row(chipModifier(onClick), verticalAlignment = Alignment.CenterVertically) {
        Text("🎧", fontSize = 15.sp)
        Spacer(Modifier.size(6.dp))
        Text(
            text = if (songs.isEmpty()) "Stash" else "Stash · ${songs.size}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun GoalChip(minutes: Int, goal: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    LaunchedEffect(minutes, goal) {
        progress.animateTo((minutes.toFloat() / goal).coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing))
    }
    Row(chipModifier(onClick), verticalAlignment = Alignment.CenterVertically) {
        val track = scheme.onSurface.copy(alpha = 0.14f)
        val arc = scheme.primary
        Canvas(Modifier.size(20.dp)) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2f
            val d = Size(size.width - stroke.width, size.height - stroke.width)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), d, style = stroke)
            drawArc(arc, -90f, 360f * progress.value, false, Offset(inset, inset), d, style = stroke)
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = "$minutes / $goal min",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun CardColumn(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .padding(20.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outline, shape)
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
    ) { content() }
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .padding(top = 18.dp)
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = scheme.onPrimary)
    }
}

/** Twelve weeks as a grid that fills in cell by cell, with the week's numbers and streak badges. */
@Composable
private fun HeatmapDialog(stats: SamusicPrefs.Stats, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val scheme = MaterialTheme.colorScheme
        val reveal = remember { Animatable(0f) }
        LaunchedEffect(Unit) { reveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }

        val today = remember { LocalDate.now() }
        val weeks = 12
        val start = remember { today.minusDays((today.dayOfWeek.value - 1).toLong() + (weeks - 1) * 7L) }
        fun minutesOn(date: LocalDate) = (stats.history[date.toEpochDay()] ?: 0) / 60
        val weekTotal = (0..6).sumOf { minutesOn(today.minusDays(it.toLong())) }
        val best = (0 until weeks * 7).maxOf { minutesOn(start.plusDays(it.toLong())) }

        CardColumn {
            Text("Your listening", style = MaterialTheme.typography.headlineMedium, color = scheme.onSurface)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("This week", "$weekTotal min")
                Stat("Best day", "$best min")
                Stat("Longest streak", "${stats.longest} d")
            }
            Spacer(Modifier.height(18.dp))
            val primary = scheme.primary
            val empty = scheme.onSurface.copy(alpha = 0.08f)
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val gap = 4.dp.toPx()
                val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
                val totalW = cell * weeks + gap * (weeks - 1)
                val left = (size.width - totalW) / 2f
                val cells = weeks * 7
                for (col in 0 until weeks) {
                    for (row in 0 until 7) {
                        val index = col * 7 + row
                        val date = start.plusDays(index.toLong())
                        if (date.isAfter(today)) continue
                        val appear = ((reveal.value * (cells + 8) - index) / 8f).coerceIn(0f, 1f)
                        if (appear <= 0f) continue
                        val m = minutesOn(date)
                        val color = when {
                            m <= 0 -> empty
                            m < 10 -> primary.copy(alpha = 0.30f)
                            m < 20 -> primary.copy(alpha = 0.50f)
                            m < 40 -> primary.copy(alpha = 0.75f)
                            else -> primary
                        }
                        val s = cell * appear
                        val x = left + col * (cell + gap) + (cell - s) / 2f
                        val y = row * (cell + gap) + (cell - s) / 2f
                        drawRoundRect(color, Offset(x, y), Size(s, s), CornerRadius(cell * 0.28f))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Streak badges", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 7, 30, 100).forEach { n ->
                    val earned = stats.longest >= n
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (earned) scheme.primary else scheme.surfaceVariant)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            "${n}d",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (earned) scheme.onPrimary else scheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            val lastWeek = (7..13).sumOf { minutesOn(today.minusDays(it.toLong())) }
            val delta = weekTotal - lastWeek
            Text(
                when {
                    lastWeek == 0 && weekTotal == 0 -> "Nothing yet this week — press play."
                    lastWeek == 0 -> "A fresh start: $weekTotal min this week."
                    delta >= 0 -> "Up ${delta} min on last week (${lastWeek} min)."
                    else -> "Down ${-delta} min on last week (${lastWeek} min)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
            val avg = (0..6).count { minutesOn(today.minusDays(it.toLong())) > 0 }.let { active ->
                if (active == 0) 0 else weekTotal / active
            }
            val peak = remember { SamusicPrefs.peakPart() }
            Text(
                buildString {
                    if (avg > 0) append("About $avg min on the days you listen. ")
                    if (peak != null) append("You listen most in the $peak.")
                }.trim(),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            val goalSec = SamusicPrefs.goalMinutes.value * 60
            if ((0..6).all { (stats.history[today.minusDays(it.toLong()).toEpochDay()] ?: 0) >= goalSec } && goalSec < 7200) {
                Text(
                    "Seven days on target — try a ${SamusicPrefs.goalMinutes.value * 2}-minute goal?",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.primary,
                )
            }
            val songs = remember { SamusicPrefs.topSongs(5) }
            if (songs.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text("Most played", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                songs.forEachIndexed { i, song ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = scheme.primary, modifier = Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (song.kept) "${song.detail} · saved offline" else song.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text("${song.count}×", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
            val artists = remember { SamusicPrefs.topArtists(3) }
            if (artists.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Top artists", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Text(
                    artists.joinToString("  ·  ") { it.name },
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
            val kept = SamusicPrefs.keptCount.value
            if (kept > 0) {
                Text(
                    "$kept favourite${if (kept == 1) "" else "s"} kept on this phone for offline listening.",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            val context = LocalContext.current
            val clipboard = LocalClipboardManager.current
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Copy backup", "Restore").forEach { label ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant)
                            .clickable {
                                if (label == "Copy backup") {
                                    clipboard.setText(AnnotatedString(SamusicPrefs.exportBackup()))
                                    android.widget.Toast.makeText(context, "Backup copied", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    val ok = SamusicPrefs.importBackup(clipboard.getText()?.text.orEmpty())
                                    android.widget.Toast.makeText(
                                        context,
                                        if (ok) "Backup restored" else "No Samusic backup on the clipboard",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface) }
                }
            }
            DialogButton("Done", onDismiss)
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Name, accent and daily goal in one place. */
@Composable
private fun MakeItYoursDialog(onDismiss: () -> Unit) {
    val palette by AppSettings.samusicPalette.collectAsStateWithLifecycle()
    val goal by SamusicPrefs.goalMinutes.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf(SamusicPrefs.greetingName()) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val scheme = MaterialTheme.colorScheme
        CardColumn {
            Text("Make it yours", style = MaterialTheme.typography.headlineMedium, color = scheme.onSurface)
            Spacer(Modifier.height(16.dp))
            Text("Your name", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it.take(24)
                    SamusicPrefs.setDisplayName(text)
                },
                singleLine = true,
                textStyle = TextStyle(color = scheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.W600),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
            Spacer(Modifier.height(18.dp))
            Text("Accent", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SamusicPalette.entries.forEach { p ->
                    val selected = p == palette
                    val scale by animateFloatAsState(
                        if (selected) 1.12f else 1f,
                        spring(dampingRatio = 0.5f, stiffness = 500f),
                        label = "swatch",
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clip(CircleShape)
                                .background(
                                    if (p == SamusicPalette.AUTO) {
                                        Brush.sweepGradient(
                                            listOf(
                                                Color(0xFF5EEAB0), Color(0xFF4FC3FF), Color(0xFFFF7A3D),
                                                Color(0xFFFF6B9A), Color(0xFF5EEAB0),
                                            ),
                                        )
                                    } else {
                                        SolidColor(Color(p.paletteDark()))
                                    },
                                )
                                .border(if (selected) 3.dp else 0.dp, scheme.onSurface, CircleShape)
                                .clickable { AppSettings.setSamusicPalette(p) },
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(p.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Daily listening goal", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120).forEach { m ->
                    val on = m == goal
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) scheme.primary else scheme.surfaceVariant)
                            .clickable { SamusicPrefs.setGoalMinutes(m) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            "$m min",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (on) scheme.onPrimary else scheme.onSurface,
                        )
                    }
                }
            }
            DialogButton("Done", onDismiss)
        }
    }
}

/** The accent a palette shows as a swatch. */
private fun SamusicPalette.paletteDark(): Long = when (this) {
    SamusicPalette.MINT -> 0xFF5EEAB0
    SamusicPalette.ROSE -> 0xFFFF6B9A
    SamusicPalette.OCEAN -> 0xFF4FC3FF
    else -> 0xFFFF7A3D
}

/**
 * Everything drawn above the app that is not part of it: the warm night tint
 * and the track-change banner. Touches pass straight through to the app.
 */
@Composable
fun SamusicOverlay() {
    val tint by SamusicPrefs.nightTint.collectAsStateWithLifecycle()
    val bannerOn by SamusicPrefs.trackBanner.collectAsStateWithLifecycle()
    val track by SamusicBus.track.collectAsStateWithLifecycle()
    val tintOn = tint == 2 || (tint == 1 && LocalTime.now().hour.let { it >= 21 || it < 6 })
    Box(Modifier.fillMaxSize()) {
        if (tintOn) Box(Modifier.fillMaxSize().background(Color(0xFFFF9A4D).copy(alpha = 0.075f)))
        if (bannerOn) TrackBanner(track)
    }
}

/** A pill that drops from the top on every track change, springs, waits, and lifts away. */
@Composable
private fun TrackBanner(track: SamusicBus.Track?) {
    val offset = remember { Animatable(-1f) }
    var shown by remember { mutableStateOf<SamusicBus.Track?>(null) }
    LaunchedEffect(track?.nonce) {
        if (track == null) return@LaunchedEffect
        shown = track
        offset.snapTo(-1f)
        offset.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 380f))
        delay(2600)
        offset.animateTo(-1f, tween(320))
    }
    val t = shown ?: return
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 8.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val shape = RoundedCornerShape(22.dp)
        Row(
            Modifier
                .widthIn(max = 380.dp)
                .graphicsLayer {
                    translationY = offset.value * (size.height + 120.dp.toPx())
                    alpha = (1f + offset.value).coerceIn(0f, 1f)
                }
                .clip(shape)
                .background(Color(0xF2151311))
                .border(1.dp, Color(0xFF352F28), shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveEqualizer(playing = true, color = scheme.primary, size = 18.dp)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Text(
                    t.title,
                    style = TextStyle(color = Color(0xFFF3EDE2), fontSize = 15.sp, fontWeight = FontWeight.W700),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (t.artist.isNotBlank()) {
                    Text(
                        t.artist,
                        style = TextStyle(color = Color(0xFFA39A8B), fontSize = 13.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
