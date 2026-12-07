package com.samusic.app.ui.samusic

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * Samusic's own settings and listening log, kept apart from the inherited
 * settings store. Idempotent [init]; everything is a StateFlow the UI reads.
 */
object SamusicPrefs {
    private var prefs: SharedPreferences? = null

    val trackBanner = MutableStateFlow(true)
    val headphonesAutoplay = MutableStateFlow(false)
    val smartRewind = MutableStateFlow(false)

    /** 0 off, 1 auto (after dark), 2 always. */
    val nightTint = MutableStateFlow(0)
    val goalMinutes = MutableStateFlow(30)
    /** Set in "Make it yours"; blank means use the name typed on the welcome screen. */
    val displayName = MutableStateFlow("")

    /** Heavy-rotation songs are shielded from cache eviction, so they play offline. */
    val offlineBackups = MutableStateFlow(true)
    val breakReminder = MutableStateFlow(false)
    val hapticTick = MutableStateFlow(true)
    val streakFreeze = MutableStateFlow(true)

    /** How many songs are currently kept as offline backups. */
    val keptCount = MutableStateFlow(0)
    val stats = MutableStateFlow(Stats())

    data class Stats(
        val todaySeconds: Int = 0,
        val streak: Int = 0,
        val longest: Int = 0,
        /** epoch day -> seconds listened. */
        val history: Map<Long, Int> = emptyMap(),
    ) {
        val todayMinutes get() = todaySeconds / 60
    }

    private val days = HashMap<Long, Int>()
    private val hours = IntArray(24)

    class Play(val title: String, val artist: String, var count: Int)

    /** media id -> what it is and how often it has been played through (30 s or more). */
    private val plays = LinkedHashMap<String, Play>()
    private var songsPlayed = 0

    /** Plays before a song counts as heavy rotation. */
    const val KEEP_AFTER = 3
    private const val KEEP_MAX = 60

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("samusic_extras", Context.MODE_PRIVATE)
        prefs = p
        trackBanner.value = p.getBoolean("track_banner", true)
        headphonesAutoplay.value = p.getBoolean("headphones_autoplay", false)
        smartRewind.value = p.getBoolean("smart_rewind", false)
        nightTint.value = p.getInt("night_tint", 0)
        goalMinutes.value = p.getInt("goal_minutes", 30)
        displayName.value = p.getString("display_name", null).orEmpty()
        offlineBackups.value = p.getBoolean("offline_backups", true)
        breakReminder.value = p.getBoolean("break_reminder", false)
        hapticTick.value = p.getBoolean("haptic_tick", true)
        streakFreeze.value = p.getBoolean("streak_freeze", true)
        songsPlayed = p.getInt("songs_played", 0)
        p.getString("hours", "").orEmpty().split(',').forEachIndexed { i, v -> if (i < 24) hours[i] = v.toIntOrNull() ?: 0 }
        p.getString("plays", "").orEmpty().split('\n').forEach { line ->
            val f = line.split('\u0001')
            val n = f.getOrNull(3)?.toIntOrNull()
            if (f.size == 4 && n != null) plays[f[0]] = Play(f[1], f[2], n)
        }
        p.getString("days", "").orEmpty().split(',').forEach { entry ->
            val parts = entry.split(':')
            val day = parts.getOrNull(0)?.toLongOrNull()
            val sec = parts.getOrNull(1)?.toIntOrNull()
            if (day != null && sec != null) days[day] = sec
        }
        publish()
        applyKept()
    }

    /** Called every few seconds while music plays. */
    fun addSeconds(seconds: Int) {
        val today = LocalDate.now().toEpochDay()
        days[today] = (days[today] ?: 0) + seconds
        hours[LocalTime.now().hour] += seconds
        prefs?.edit()
            ?.putString("days", days.entries.sortedBy { it.key }.takeLast(400).joinToString(",") { "${it.key}:${it.value}" })
            ?.putString("hours", hours.joinToString(","))
            ?.apply()
        publish()
    }

    private fun publish() {
        val today = LocalDate.now().toEpochDay()
        var d = today
        if ((days[d] ?: 0) < MIN_SECONDS) d--
        var streak = 0
        var lastForgiven = Long.MAX_VALUE
        while (true) {
            if ((days[d] ?: 0) >= MIN_SECONDS) {
                streak++
                d--
            } else if (
                streakFreeze.value && streak > 0 &&
                (days[d - 1] ?: 0) >= MIN_SECONDS &&
                (lastForgiven == Long.MAX_VALUE || lastForgiven - d >= 7)
            ) {
                // One missed day a week is forgiven, so a bad Tuesday doesn't undo a month.
                lastForgiven = d
                d--
            } else break
        }
        var longest = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (day in days.keys.sorted()) {
            if ((days[day] ?: 0) < MIN_SECONDS) continue
            run = if (day == prev + 1) run + 1 else 1
            prev = day
            if (run > longest) longest = run
        }
        stats.value = Stats(days[today] ?: 0, streak, longest, HashMap(days))
    }

    /** True once per day, the first time today's goal is met. */
    fun consumeGoalCelebration(): Boolean {
        val p = prefs ?: return false
        val today = LocalDate.now().toEpochDay()
        val met = stats.value.todaySeconds >= goalMinutes.value * 60
        if (!met || p.getLong("goal_celebrated_day", -1L) == today) return false
        p.edit().putLong("goal_celebrated_day", today).apply()
        return true
    }

    /** What Home calls the person: the name they chose here, else the one they gave the welcome screen. */
    fun greetingName(): String =
        displayName.value.ifBlank { com.samusic.app.data.listentogether.ListenTogether.nickname() }.trim()

    fun setTrackBanner(v: Boolean) { trackBanner.value = v; prefs?.edit()?.putBoolean("track_banner", v)?.apply() }
    fun setHeadphonesAutoplay(v: Boolean) { headphonesAutoplay.value = v; prefs?.edit()?.putBoolean("headphones_autoplay", v)?.apply() }
    fun setSmartRewind(v: Boolean) { smartRewind.value = v; prefs?.edit()?.putBoolean("smart_rewind", v)?.apply() }
    fun setNightTint(v: Int) { nightTint.value = v; prefs?.edit()?.putInt("night_tint", v)?.apply() }
    fun setGoalMinutes(v: Int) { goalMinutes.value = v; prefs?.edit()?.putInt("goal_minutes", v)?.apply() }
    fun setDisplayName(v: String) {
        val clean = v.trim().take(24)
        displayName.value = clean
        prefs?.edit()?.putString("display_name", clean)?.apply()
    }

    fun setOfflineBackups(v: Boolean) { offlineBackups.value = v; prefs?.edit()?.putBoolean("offline_backups", v)?.apply(); applyKept() }
    fun setBreakReminder(v: Boolean) { breakReminder.value = v; prefs?.edit()?.putBoolean("break_reminder", v)?.apply() }
    fun setHapticTick(v: Boolean) { hapticTick.value = v; prefs?.edit()?.putBoolean("haptic_tick", v)?.apply() }
    fun setStreakFreeze(v: Boolean) { streakFreeze.value = v; prefs?.edit()?.putBoolean("streak_freeze", v)?.apply(); publish() }

    /** A song played through for 30 s: counted for the stats and for the offline backups. */
    fun recordPlay(mediaId: String, title: String, artist: String) {
        val play = plays.getOrPut(mediaId) { Play(title, artist, 0) }
        play.count++
        songsPlayed++
        if (plays.size > 400) {
            plays.entries.filter { it.value.count <= 1 }.take(plays.size - 400).forEach { plays.remove(it.key) }
        }
        prefs?.edit()
            ?.putString("plays", plays.entries.joinToString("\n") { "${it.key}\u0001${it.value.title.clean()}\u0001${it.value.artist.clean()}\u0001${it.value.count}" })
            ?.putInt("songs_played", songsPlayed)
            ?.apply()
        applyKept()
    }

    private fun String.clean() = replace('\n', ' ').replace('\u0001', ' ')

    /** The songs on heavy rotation, handed to the audio cache so eviction leaves them be. */
    private fun applyKept() {
        val ids = if (!offlineBackups.value) emptySet() else plays.entries
            .filter { it.value.count >= KEEP_AFTER && !it.key.contains(':') }
            .sortedByDescending { it.value.count }
            .take(KEEP_MAX)
            .map { it.key }
            .toSet()
        keptCount.value = ids.size
        com.samusic.app.playback.AudioCache.setKeptSongs(ids)
    }

    fun playCount(mediaId: String): Int = plays[mediaId]?.count ?: 0

    fun isKept(mediaId: String): Boolean = offlineBackups.value && (plays[mediaId]?.count ?: 0) >= KEEP_AFTER

    class Ranked(val name: String, val detail: String, val count: Int, val kept: Boolean)

    fun topSongs(n: Int): List<Ranked> = plays.entries.sortedByDescending { it.value.count }.take(n)
        .map { Ranked(it.value.title, it.value.artist, it.value.count, isKept(it.key)) }

    fun topArtists(n: Int): List<Ranked> = plays.values.filter { it.artist.isNotBlank() }
        .groupBy { it.artist }
        .map { (artist, list) -> Ranked(artist, "", list.sumOf { it.count }, false) }
        .sortedByDescending { it.count }.take(n)

    /** "morning", "afternoon", "evening" or "night" — when most of the listening happens. */
    fun peakPart(): String? {
        if (hours.sum() < 600) return null
        fun sum(range: IntRange) = range.sumOf { hours[it] }
        val parts = listOf(
            "morning" to sum(5..11),
            "afternoon" to sum(12..16),
            "evening" to sum(17..21),
            "night" to (sum(22..23) + sum(0..4)),
        )
        return parts.maxByOrNull { it.second }?.first
    }

    val totalSongs: Int get() = songsPlayed

    /** The next milestone not yet announced, once, or null. */
    fun nextMilestone(): String? {
        val p = prefs ?: return null
        val checks = buildList {
            listOf(10, 50, 100, 250, 500, 1000, 2500).forEach { add(Triple("songs_$it", songsPlayed >= it, "$it songs played")) }
            listOf(3, 7, 14, 30, 100).forEach { add(Triple("streak_$it", stats.value.longest >= it, "$it-day listening streak")) }
            listOf(10, 50, 100, 500).forEach { add(Triple("hours_$it", days.values.sum() / 3600 >= it, "$it hours of music")) }
        }
        val hit = checks.firstOrNull { (key, reached, _) -> reached && !p.getBoolean("ms_$key", false) } ?: return null
        // First run on an existing log: mark the lot as seen rather than a flood of toasts.
        p.edit().putBoolean("ms_${hit.first}", true).apply()
        return hit.third
    }

    /** Everything Samusic keeps about the listening, as text that can be pasted back later. */
    fun exportBackup(): String {
        val o = JSONObject()
        o.put("v", 1)
        o.put("name", displayName.value)
        o.put("goal", goalMinutes.value)
        o.put("songs", songsPlayed)
        o.put("days", JSONObject().also { j -> days.forEach { (k, v) -> j.put(k.toString(), v) } })
        o.put("hours", JSONArray(hours.toList()))
        o.put("plays", JSONArray().also { a ->
            plays.forEach { (id, pl) -> a.put(JSONObject().put("id", id).put("t", pl.title).put("a", pl.artist).put("n", pl.count)) }
        })
        return "samusic-backup:" + android.util.Base64.encodeToString(o.toString().toByteArray(), android.util.Base64.NO_WRAP)
    }

    /** Merges a backup in, keeping the larger number everywhere. False if the text isn't one. */
    fun importBackup(text: String): Boolean = try {
        val raw = text.trim().removePrefix("samusic-backup:")
        val o = JSONObject(String(android.util.Base64.decode(raw, android.util.Base64.NO_WRAP)))
        o.optJSONObject("days")?.let { j -> j.keys().forEach { k -> days[k.toLong()] = maxOf(days[k.toLong()] ?: 0, j.getInt(k)) } }
        o.optJSONArray("hours")?.let { a -> for (i in 0 until minOf(24, a.length())) hours[i] = maxOf(hours[i], a.getInt(i)) }
        o.optJSONArray("plays")?.let { a ->
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                val id = e.getString("id")
                val n = e.getInt("n")
                val have = plays[id]
                if (have == null) plays[id] = Play(e.optString("t"), e.optString("a"), n) else have.count = maxOf(have.count, n)
            }
        }
        songsPlayed = maxOf(songsPlayed, o.optInt("songs"))
        prefs?.edit()
            ?.putString("days", days.entries.sortedBy { it.key }.takeLast(400).joinToString(",") { "${it.key}:${it.value}" })
            ?.putString("hours", hours.joinToString(","))
            ?.putString("plays", plays.entries.joinToString("\n") { "${it.key}\u0001${it.value.title.clean()}\u0001${it.value.artist.clean()}\u0001${it.value.count}" })
            ?.putInt("songs_played", songsPlayed)
            ?.apply()
        publish()
        applyKept()
        true
    } catch (e: Exception) {
        false
    }

    private const val MIN_SECONDS = 60
}

/** The latest track change, for the banner. [nonce] makes repeats of the same song distinct. */
object SamusicBus {
    data class Track(val title: String, val artist: String, val nonce: Long)

    val track = MutableStateFlow<Track?>(null)
    private var counter = 0L

    fun announce(title: String?, artist: String?) {
        if (title.isNullOrBlank()) return
        track.value = Track(title, artist.orEmpty(), ++counter)
    }
}
