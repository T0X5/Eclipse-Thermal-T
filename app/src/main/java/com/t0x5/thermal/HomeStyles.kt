package com.t0x5.thermal

/** Pure style tokens for the home battery card and mode tiles (no Compose imports). */
internal data class ModeStyle(
    val id: String,
    val label: String,
    val tier: Int,
    val dark: Long,
    val light: Long,
)

internal data class BatteryBand(
    val min: Int,
    val label: String,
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
            ModeStyle("danger", "极限", 4, 0xFFFF6B81, 0xFFDC2626),
        )

    /** Battery water color/level bands, checked high to low. */
    val bands =
        listOf(
            BatteryBand(80, "电量充沛", 0xFF34D399, 0xFF059669),
            BatteryBand(60, "电量良好", 0xFF38BDF8, 0xFF0284C7),
            BatteryBand(40, "电量适中", 0xFFFBBF24, 0xFFD97706),
            BatteryBand(20, "电量偏低", 0xFFFB923C, 0xFFEA580C),
            BatteryBand(0, "电量极低", 0xFFF87171, 0xFFDC2626),
        )

    fun mode(id: String): ModeStyle? = modes.firstOrNull { it.id == id }

    fun modeAccent(id: String, dark: Boolean): Long? =
        mode(id)?.let { if (dark) it.dark else it.light }

    fun battery(level: Int): BatteryBand? {
        if (level < 0) return null
        val pct = level.coerceAtMost(100)
        return bands.firstOrNull { pct >= it.min }
    }

    fun batteryColor(level: Int, dark: Boolean): Long? =
        battery(level)?.let { if (dark) it.dark else it.light }
}
