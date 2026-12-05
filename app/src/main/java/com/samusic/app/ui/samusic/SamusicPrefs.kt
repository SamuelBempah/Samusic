package com.samusic.app.ui.samusic

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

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
    val displayName = MutableStateFlow("Samuel")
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

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("samusic_extras", Context.MODE_PRIVATE)
        prefs = p
        trackBanner.value = p.getBoolean("track_banner", true)
        headphonesAutoplay.value = p.getBoolean("headphones_autoplay", false)
        smartRewind.value = p.getBoolean("smart_rewind", false)
        nightTint.value = p.getInt("night_tint", 0)
        goalMinutes.value = p.getInt("goal_minutes", 30)
        displayName.value = p.getString("display_name", null)?.takeIf { it.isNotBlank() } ?: "Samuel"
        p.getString("days", "").orEmpty().split(',').forEach { entry ->
            val parts = entry.split(':')
            val day = parts.getOrNull(0)?.toLongOrNull()
            val sec = parts.getOrNull(1)?.toIntOrNull()
            if (day != null && sec != null) days[day] = sec
        }
        publish()
    }

    /** Called every few seconds while music plays. */
    fun addSeconds(seconds: Int) {
        val today = LocalDate.now().toEpochDay()
        days[today] = (days[today] ?: 0) + seconds
        prefs?.edit()?.putString(
            "days",
            days.entries.sortedBy { it.key }.takeLast(400).joinToString(",") { "${it.key}:${it.value}" },
        )?.apply()
        publish()
    }

    private fun publish() {
        val today = LocalDate.now().toEpochDay()
        var d = today
        if ((days[d] ?: 0) < MIN_SECONDS) d--
        var streak = 0
        while ((days[d] ?: 0) >= MIN_SECONDS) {
            streak++
            d--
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

    fun setTrackBanner(v: Boolean) { trackBanner.value = v; prefs?.edit()?.putBoolean("track_banner", v)?.apply() }
    fun setHeadphonesAutoplay(v: Boolean) { headphonesAutoplay.value = v; prefs?.edit()?.putBoolean("headphones_autoplay", v)?.apply() }
    fun setSmartRewind(v: Boolean) { smartRewind.value = v; prefs?.edit()?.putBoolean("smart_rewind", v)?.apply() }
    fun setNightTint(v: Int) { nightTint.value = v; prefs?.edit()?.putInt("night_tint", v)?.apply() }
    fun setGoalMinutes(v: Int) { goalMinutes.value = v; prefs?.edit()?.putInt("goal_minutes", v)?.apply() }
    fun setDisplayName(v: String) {
        val clean = v.trim().take(24).ifBlank { "Samuel" }
        displayName.value = clean
        prefs?.edit()?.putString("display_name", clean)?.apply()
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
