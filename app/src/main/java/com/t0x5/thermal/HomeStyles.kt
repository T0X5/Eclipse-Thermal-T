package com.t0x5.thermal

import kotlin.math.roundToInt

/** Pure style tokens for the home battery card and mode tiles (no Compose imports). */
internal data class ModeStyle(
    val id: String,
    val label: String,
    val tier: Int,
    val dark: Long,
    val light: Long,
)

internal data class BatteryStop(
    val pct: Int,
    val dark: Long,
    val light: Long,
)

internal object HomeStyles {
    /** Mode identity by tier: cool -> pro -> extreme -> danger. */
    val modes =
        listOf(
            ModeStyle("cool", "清凉", 1, 0xFF4BD6E8, 0xFF0891B2),
            ModeStyle("pro", "均衡", 2, 0xFF8B9BFF, 0xFF4F5BD5),
            ModeStyle("extreme", "强悍", 3, 0xFFFFA94D, 0xFFD97706),
            ModeStyle("danger", "极限", 4, 0xFFFF6A1F, 0xFFD93A0F),
        )

    /** Fire gradient (bright ember -> flame -> deep red) for the danger ("burning") tile. */
    val flameGradient = listOf(0xFFFFC857, 0xFFFF6A1F, 0xFFD7261E)

    /** Battery-level gradient: red (empty) -> amber -> yellow -> lime -> green (full). */
    val batteryStops =
        listOf(
            BatteryStop(0, 0xFFFF453A, 0xFFD92D20),
            BatteryStop(20, 0xFFFF9F0A, 0xFFEA580C),
            BatteryStop(45, 0xFFFFD60A, 0xFFEAB308),
            BatteryStop(70, 0xFFA3E635, 0xFF65A30D),
            BatteryStop(100, 0xFF34D399, 0xFF059669),
        )

    /** Dedicated charging color (cool cyan-blue), distinct from the level gradient. */
    const val CHARGING_DARK = 0xFF38E1FF
    const val CHARGING_LIGHT = 0xFF0EA5E9

    fun mode(id: String): ModeStyle? = modes.firstOrNull { it.id == id }

    fun modeAccent(id: String, dark: Boolean): Long? =
        mode(id)?.let { if (dark) it.dark else it.light }

    fun chargingColor(dark: Boolean): Long = if (dark) CHARGING_DARK else CHARGING_LIGHT

    private fun argbLerp(from: Long, to: Long, t: Float): Long {
        fun ch(shift: Int): Long {
            val a = ((from shr shift) and 0xFF).toFloat()
            val b = ((to shr shift) and 0xFF).toFloat()
            return (a + (b - a) * t).roundToInt().coerceIn(0, 255).toLong()
        }
        return (0xFFL shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Continuous battery-level color (0-100): interpolated between level stops. */
    fun batteryColor(level: Int, dark: Boolean): Long? {
        if (level < 0) return null
        val pct = level.coerceIn(0, 100)
        val stops = batteryStops
        val hi = stops.indexOfFirst { it.pct >= pct }
        if (hi <= 0) {
            val first = stops[0]
            return if (dark) first.dark else first.light
        }
        val a = stops[hi - 1]
        val b = stops[hi]
        val span = (b.pct - a.pct).coerceAtLeast(1)
        val t = (pct - a.pct).toFloat() / span
        return argbLerp(
            if (dark) a.dark else a.light,
            if (dark) b.dark else b.light,
            t,
        )
    }

    /** Home card color: charging color while charging below full, level color otherwise. */
    fun batteryDisplayColor(level: Int, charging: Boolean, dark: Boolean): Long? {
        if (level < 0) return null
        return if (charging && level < 100) chargingColor(dark) else batteryColor(level, dark)
    }
}
