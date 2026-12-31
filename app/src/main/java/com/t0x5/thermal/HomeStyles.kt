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

    /** Aurora-like battery gradient stops from empty to full (no muddy amber). */
    val batteryStops =
        listOf(
            BatteryStop(0, 0xFFFF4D6D, 0xFFE8365A),
            BatteryStop(12, 0xFFFF7A59, 0xFFF2613C),
            BatteryStop(28, 0xFFD96CE8, 0xFFB24BD4),
            BatteryStop(50, 0xFF5B8DEF, 0xFF3F6FE0),
            BatteryStop(75, 0xFF22C7E8, 0xFF0EA9CC),
            BatteryStop(100, 0xFF2FE0A0, 0xFF12B584),
        )

    fun mode(id: String): ModeStyle? = modes.firstOrNull { it.id == id }

    fun modeAccent(id: String, dark: Boolean): Long? =
        mode(id)?.let { if (dark) it.dark else it.light }

    private fun argbLerp(from: Long, to: Long, t: Float): Long {
        fun ch(shift: Int): Long {
            val a = ((from shr shift) and 0xFF).toFloat()
            val b = ((to shr shift) and 0xFF).toFloat()
            return (a + (b - a) * t).roundToInt().coerceIn(0, 255).toLong()
        }
        return (0xFFL shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Continuous battery color (0-100): interpolated between gradient stops. */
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
}
