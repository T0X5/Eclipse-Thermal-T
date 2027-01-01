package com.t0x5.thermal

import java.util.Locale
import java.util.UUID

/**
 * Pure Kotlin B8X protocol codec (no Android imports).
 *
 * Protocol facts (GATT FFE0/FFE1/FFE4, 0x13 status frame, 0x20 mode frame,
 * 0x26 freeze frame) are derived from the open-source projects
 * LAmireuxP/cooler-overclock (MIT) and Rainpomelo/b9x-fusion.
 */
internal data class CoolerPreset(
    val name: String,
    val targetTemp: Int,
    val wind: Int,
    val cold: Int,
    val windOverclock: Int,
    val coldOverclock: Int,
)

internal data class CoolerLedEffect(val code: Int, val name: String)

internal data class CoolerStatus(
    val runMode: Int,
    val powerTier: Int,
    val coldLevel: Int,
    val windLevel: Int,
    val targetTemp: Int,
    val coldTempC: Float,
    val hotTempC: Int,
    val coldOutput: Int,
    val windDuty: Int,
    val fanRpm: Int,
    val lightOn: Boolean,
    val ledType: Int,
    val quickSwitch: Int,
    val flags: Int,
    val countdown: Int,
) {
    val modeName: String
        get() =
            when (runMode) {
                0 -> "智能变频"
                1 -> "固定功率"
                3 -> "专家模式"
                else -> "模式 $runMode"
            }

    val powerLabel: String
        get() =
            when (powerTier) {
                0 -> "10W"
                1 -> "20W"
                2 -> "30W"
                else -> "—"
            }

    val coldIntensity: String
        get() =
            when {
                coldOutput < 145 -> "弱"
                coldOutput < 155 -> "中"
                coldOutput < 175 -> "强"
                else -> "极强"
            }

    val freezeOn: Boolean get() = flags and 0x80 != 0
    val hotAlarm: Boolean get() = flags and 0x10 != 0
    val coldAlarm: Boolean get() = flags and 0x20 != 0
    val timedOn: Boolean get() = flags and 0x04 != 0
    val timedRepeat: Boolean get() = flags and 0x08 != 0
}

internal object CoolerProtocol {
    const val DEVICE_NAME = "Flydigi B8X"
    const val SERVICE_UUID = "0000ffe0-0000-1000-8000-00805f9b34fb"
    const val WRITE_UUID = "0000ffe1-0000-1000-8000-00805f9b34fb"
    const val NOTIFY_UUID = "0000ffe4-0000-1000-8000-00805f9b34fb"
    const val CCCD_UUID = "00002902-0000-1000-8000-00805f9b34fb"

    val serviceUuid: UUID = UUID.fromString(SERVICE_UUID)
    val writeUuid: UUID = UUID.fromString(WRITE_UUID)
    val notifyUuid: UUID = UUID.fromString(NOTIFY_UUID)
    val cccdUuid: UUID = UUID.fromString(CCCD_UUID)

    const val OP_STATE = 0x13
    const val OP_SET_MODE = 0x20
    const val OP_QUICK_SWITCH = 0x21
    const val OP_READ_CURVE = 0x22
    const val OP_MAC = 0x24
    const val OP_FREEZE = 0x26
    const val OP_LED_QUERY = 0x51
    const val OP_TIMER_QUERY = 0x61
    const val OP_HANDSHAKE = 0xA5

    /** B8X Smart presets: Silent / Standard / Max. */
    val smartPresets =
        listOf(
            CoolerPreset("静音", targetTemp = 6, wind = 4000, cold = 92, windOverclock = 4000, coldOverclock = 145),
            CoolerPreset("标准", targetTemp = 2, wind = 4000, cold = 92, windOverclock = 4500, coldOverclock = 155),
            CoolerPreset("极寒", targetTemp = 0, wind = 4000, cold = 92, windOverclock = 5700, coldOverclock = 175),
        )

    /** B8X Fixed presets: Energy saving / Strong / Max. */
    val fixedPresets =
        listOf(
            CoolerPreset("节能", targetTemp = 0, wind = 4000, cold = 145, windOverclock = 4000, coldOverclock = 145),
            CoolerPreset("强劲", targetTemp = 0, wind = 4500, cold = 155, windOverclock = 4500, coldOverclock = 155),
            CoolerPreset("极强", targetTemp = 0, wind = 5700, cold = 175, windOverclock = 5700, coldOverclock = 175),
        )

    private val ledPalette =
        listOf(0xFF0000, 0xFF6A00, 0xFFFF00, 0x00FF00, 0x00FFFF, 0x0000FF, 0x9A00FF, 0xFF0080)

    /** Effects offered by the B8X (Smart Control is only valid in Smart/Expert modes). */
    fun ledEffects(runMode: Int): List<CoolerLedEffect> {
        val effects =
            mutableListOf(
                CoolerLedEffect(0x03, "流光"),
                CoolerLedEffect(0x06, "渐变"),
                CoolerLedEffect(0x05, "呼吸"),
                CoolerLedEffect(0x04, "切换"),
                CoolerLedEffect(0x0B, "常亮"),
                CoolerLedEffect(0x10, "多色旋转"),
                CoolerLedEffect(0x11, "跳动"),
            )
        if (runMode == 0 || runMode == 3) effects.add(0, CoolerLedEffect(0x0C, "智能灯效"))
        return effects
    }

    /** Selected smart preset by reported setpoints/target, tolerant of firmware quirks. */
    fun smartPresetIndex(status: CoolerStatus): Int? {
        if (status.runMode != 0) return null
        smartPresets
            .indexOfFirst {
                it.coldOverclock == status.coldLevel && it.windOverclock == status.windLevel
            }
            .takeIf { it >= 0 }
            ?.let {
                return it
            }
        smartPresets
            .indexOfFirst { it.cold == status.coldLevel && it.wind == status.windLevel }
            .takeIf { it >= 0 }
            ?.let {
                return it
            }
        return smartPresets.indexOfFirst { it.targetTemp == status.targetTemp }.takeIf { it >= 0 }
    }

    fun fixedPresetIndex(status: CoolerStatus): Int? {
        if (status.runMode != 1) return null
        fixedPresets
            .indexOfFirst { it.cold == status.coldLevel && it.wind == status.windLevel }
            .takeIf { it >= 0 }
            ?.let {
                return it
            }
        return fixedPresets.indexOfFirst { it.cold == status.coldLevel }.takeIf { it >= 0 }
    }

    fun parseStatus(frame: ByteArray): CoolerStatus? {
        if (frame.size < 20 || (frame[0].toInt() and 0xFF) != OP_STATE) return null
        fun u(i: Int) = frame[i].toInt() and 0xFF
        val hi = frame[7].toInt()
        val dec = u(8)
        val coldTemp = if (hi < 0) hi - dec / 10f else hi + dec / 10f
        return CoolerStatus(
            runMode = (u(2) shr 4) and 0x0F,
            powerTier = u(2) and 0x0F,
            coldLevel = u(3),
            windLevel = u(4) * 100 + u(5),
            targetTemp = u(6),
            coldTempC = coldTemp,
            hotTempC = frame[9].toInt(),
            coldOutput = u(10),
            windDuty = u(11),
            fanRpm = u(12) * 100 + u(13),
            lightOn = u(14) == 0xFF,
            ledType = u(15),
            quickSwitch = u(16),
            flags = u(17),
            countdown = (u(18) shl 8) or u(19),
        )
    }

    fun formatTemp(value: Float): String = String.format(Locale.US, "%.1f", value)

    /** Any Flydigi cooler advertised name (future models included). */
    fun isFlydigiName(name: String?): Boolean = name?.startsWith("Flydigi") == true

    /** Short display name: "Flydigi B8X" -> "B8X". */
    fun friendlyName(advertised: String): String =
        advertised.removePrefix("Flydigi ").trim().ifEmpty { advertised }

    fun smartPreset(index: Int): ByteArray {
        val p = smartPresets[index.coerceIn(0, smartPresets.lastIndex)]
        return frame(
            0x20,
            0x00,
            p.coldOverclock,
            p.windOverclock / 100,
            p.windOverclock % 100,
            p.targetTemp,
            p.cold,
            p.wind / 100,
            p.wind % 100,
        )
    }

    fun fixedPreset(index: Int): ByteArray {
        val p = fixedPresets[index.coerceIn(0, fixedPresets.lastIndex)]
        return frame(
            0x20,
            0x01,
            p.cold,
            p.wind / 100,
            p.wind % 100,
            0x00,
            92,
            4000 / 100,
            4000 % 100,
        )
    }

    fun expert(target: Int, windMax: Int): ByteArray {
        val t = target.coerceIn(1, 20)
        val w = windMax.coerceIn(4000, 5500)
        return frame(0x20, 0x03, 175, w / 100, w % 100, t, 0x00, 0x00, 0x00)
    }

    fun freeze(on: Boolean): ByteArray = frame(0x26, if (on) 0x01 else 0x00, 0x00, 0x00)

    fun handshake(): ByteArray = frame(0xA5, 0xA0, 0x00, 0x00)

    fun queryState(): ByteArray = byteArrayOf(OP_STATE.toByte())

    fun queryLed(): ByteArray = frame(0x51, 0x00)

    fun queryTimer(): ByteArray = byteArrayOf(OP_TIMER_QUERY.toByte())

    fun queryMac(): ByteArray = frame(0x24, 0x00)

    fun ledPower(on: Boolean): ByteArray =
        byteArrayOf(0x10, if (on) 0xFF.toByte() else 0x00)

    /** 0x50 LED selection frame with zero parameters. */
    fun ledSelection(effect: Int): ByteArray {
        val f = ByteArray(20)
        f[0] = 0x50
        f[1] = effect.toByte()
        f[19] = checksum(f).toByte()
        return f
    }

    /**
     * Full 0x50 LED config frame(s) for [effect] with default palette and
     * [brightness] (20..100). Non-colour effects fall back to selection.
     */
    fun ledConfig(effect: Int, brightness: Int): List<ByteArray> {
        val colors =
            when (effect) {
                0x0B -> listOf(0xFFFFFF)
                0x06, 0x05, 0x04 -> ledPalette
                0x10 -> ledPalette.take(3)
                0x11 -> ledPalette.take(2)
                else -> emptyList()
            }
        if (colors.isEmpty()) return listOf(ledSelection(effect))
        val speed =
            when (effect) {
                0x06 -> 8
                0x05, 0x04, 0x10 -> 5
                else -> 0
            }
        val b = brightness.coerceIn(20, 100)
        val packets = (colors.size + 3) / 4
        val frames = ArrayList<ByteArray>(packets)
        for (p in 1..packets) {
            val f = ByteArray(20)
            f[0] = 0x50
            f[1] = effect.toByte()
            f[2] = speed.toByte()
            f[3] = colors.size.toByte()
            f[4] = p.toByte()
            val chunk = colors.drop((p - 1) * 4).take(4)
            for ((i, rgb) in chunk.withIndex()) {
                val off = 5 + i * 3
                f[off] = ((rgb shr 16) and 0xFF).toByte()
                f[off + 1] = ((rgb shr 8) and 0xFF).toByte()
                f[off + 2] = (rgb and 0xFF).toByte()
            }
            f[17] = b.toByte()
            f[18] = 0
            f[19] = checksum(f).toByte()
            frames.add(f)
        }
        return frames
    }

    fun timedShutdown(repeat: Boolean, enable: Boolean, minutes: Int): ByteArray {
        val m = minutes.coerceIn(0, 1439)
        return frame(
            0x60,
            if (repeat) 1 else 0,
            if (enable) 1 else 0,
            (m shr 8) and 0xFF,
            m and 0xFF,
        )
    }

    private fun checksum(frame: ByteArray): Int {
        var sum = 0
        for (i in 0..18) sum += frame[i].toInt() and 0xFF
        return sum and 0xFF
    }

    private fun frame(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
}
