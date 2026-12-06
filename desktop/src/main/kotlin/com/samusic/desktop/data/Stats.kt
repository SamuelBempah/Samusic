package com.samusic.desktop.data

import com.samusic.desktop.AppDirs
import com.samusic.desktop.play.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/** Listening time per day: the streak, the daily goal and the heatmap, as on the phone. */
object Stats {
    data class Snapshot(val todaySeconds: Int = 0, val streak: Int = 0, val longest: Int = 0, val days: Map<Long, Int> = emptyMap()) {
        val todayMinutes get() = todaySeconds / 60
    }

    private val file = File(AppDirs.home, "listening.txt")
    private val days = HashMap<Long, Int>()
    val snapshot = MutableStateFlow(Snapshot())
    val goalMinutes = MutableStateFlow(Prefs.int("goal", 30))
    val freeze get() = Settings.streakFreeze
    val goalMet = MutableStateFlow(false)

    private fun today() = LocalDate.now().toEpochDay()

    fun start() {
        runCatching { file.readLines().forEach { l -> l.split(' ').takeIf { it.size == 2 }?.let { days[it[0].toLong()] = it[1].toInt() } } }
        publish()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            var ticks = 0
            while (true) {
                delay(1000)
                if (Player.playing.value) {
                    days.merge(today(), 1, Int::plus)
                    if (++ticks % 15 == 0) save()
                    publish()
                }
            }
        }
    }

    fun refresh() = publish()

    fun setGoal(m: Int) { goalMinutes.value = m; Prefs.setInt("goal", m); publish() }

    private fun save() { runCatching { file.writeText(days.entries.joinToString("\n") { "${it.key} ${it.value}" }) } }

    private fun publish() {
        val t = today()
        var streak = 0
        var d = t
        if ((days[d] ?: 0) == 0) d -= 1
        while ((days[d] ?: 0) > 0 || (freeze.value && streak > 0 && (days[d - 1] ?: 0) > 0 && (days[d] ?: 0) == 0)) { if ((days[d] ?: 0) > 0) streak++; d -= 1 }
        var longest = 0; var run = 0
        days.keys.sorted().let { ks -> var prev = Long.MIN_VALUE; for (k in ks) { run = if (k == prev + 1) run + 1 else 1; longest = maxOf(longest, run); prev = k } }
        snapshot.value = Snapshot(days[t] ?: 0, streak, maxOf(longest, streak), HashMap(days))
        goalMet.value = (days[t] ?: 0) >= goalMinutes.value * 60
    }
}

/** Small string/int preferences that do not belong to the on/off settings. */
object Prefs {
    private val file = File(AppDirs.home, "prefs.properties")
    private val p = java.util.Properties().apply { runCatching { file.inputStream().use { load(it) } } }
    fun str(k: String, d: String) = p.getProperty(k, d)
    fun int(k: String, d: Int) = p.getProperty(k)?.toIntOrNull() ?: d
    fun setStr(k: String, v: String) { p.setProperty(k, v); runCatching { file.outputStream().use { p.store(it, null) } } }
    fun setInt(k: String, v: Int) = setStr(k, v.toString())
}

/** The accent colour the person picked. */
enum class Accent(val label: String, val color: Long) {
    EMBER("Ember", 0xFFFF7A3D), MINT("Mint", 0xFF5EEAB0), ROSE("Rose", 0xFFFF6B9A), OCEAN("Ocean", 0xFF4FC3FF);
}
