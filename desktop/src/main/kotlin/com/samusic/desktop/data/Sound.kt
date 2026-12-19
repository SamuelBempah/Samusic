package com.samusic.desktop.data

import com.samusic.desktop.play.Player
import kotlinx.coroutines.flow.MutableStateFlow

/** Playback speed and the ten-band equalizer, remembered between runs. */
object Sound {
    val labels = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val presets = linkedMapOf(
        "Flat" to List(10) { 0.0 },
        "Bass boost" to listOf(6.0, 5.0, 4.0, 2.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        "Vocal" to listOf(-2.0, -1.0, 0.0, 2.0, 4.0, 4.0, 3.0, 1.0, 0.0, -1.0),
        "Treble" to listOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 3.0, 5.0, 6.0, 6.0),
        "Acoustic" to listOf(3.0, 3.0, 2.0, 1.0, 1.0, 1.0, 2.0, 3.0, 3.0, 2.0),
        "Electronic" to listOf(5.0, 4.0, 1.0, 0.0, -2.0, 2.0, 1.0, 3.0, 5.0, 5.0),
    )
    val bands = MutableStateFlow(Prefs.str("eq", "").split(',').mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == 10 } ?: List(10) { 0.0 })
    val speed = MutableStateFlow(Prefs.str("speed", "1.0").toDoubleOrNull() ?: 1.0)

    fun apply() { Player.setBands(bands.value); Player.setSpeed(speed.value); applyBoost() }

    /** Louder by 6 dB when the setting is on: for earbuds and quiet laptops. */
    fun applyBoost() = Player.setBoost(if (Settings.loudBoost.value) 6.0 else 0.0)

    fun setBand(i: Int, v: Double) { bands.value = bands.value.toMutableList().also { it[i] = v }; Prefs.setStr("eq", bands.value.joinToString(",")); Player.setBands(bands.value) }
    fun preset(g: List<Double>) { bands.value = g; Prefs.setStr("eq", g.joinToString(",")); Player.setBands(g) }
    fun setSpeed(v: Double) { speed.value = v; Prefs.setStr("speed", v.toString()); Player.setSpeed(v) }
}
