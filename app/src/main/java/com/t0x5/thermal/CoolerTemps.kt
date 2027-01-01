package com.t0x5.thermal

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File

/** Reads real device temperatures, skipping thermal trip-point zones. */
object CoolerTemps {
    private val tripWords = listOf("trip", "limit", "crit", "max", "hot", "cool", "quiet", "hw")

    fun readCpuTemp(): Float? {
        val zones =
            File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
                ?: return null
        val core = ArrayList<Float>()
        var fallback: Float? = null
        for (zone in zones) {
            val type =
                runCatching { File(zone, "type").readText().trim() }.getOrNull() ?: continue
            val lower = type.lowercase()
            if (tripWords.any { lower.contains(it) }) continue
            val raw =
                runCatching { File(zone, "temp").readText().trim().toInt() }.getOrNull()
                    ?: continue
            val temp = raw / 1000f
            if (temp !in 15f..120f) continue
            if (lower.startsWith("cpu-") && lower.any { it.isDigit() }) {
                core.add(temp)
            } else if (fallback == null &&
                (lower.contains("cpu") ||
                    lower.contains("soc") ||
                    lower.contains("tsens") ||
                    lower.startsWith("ap"))
            ) {
                fallback = temp
            }
        }
        if (core.isNotEmpty()) return core.maxOrNull()
        return fallback
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun readBatteryTemp(context: Context?): Float? {
        val zones =
            File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
        if (zones != null) {
            var fallback: Float? = null
            for (zone in zones) {
                val type =
                    runCatching { File(zone, "type").readText().trim() }.getOrNull()?.lowercase()
                        ?: continue
                if (type != "battery" && type != "batt_temp" && type != "battery_temp") continue
                val raw =
                    runCatching { File(zone, "temp").readText().trim().toInt() }.getOrNull()
                        ?: continue
                val temp = raw / 1000f
                if (temp !in 0f..80f) continue
                if (type == "battery") return temp
                if (fallback == null) fallback = temp
            }
            if (fallback != null) return fallback
        }
        val supply = File("/sys/class/power_supply/battery/temp")
        runCatching { supply.readText().trim().toInt() / 10f }.getOrNull()?.let {
            if (it in 0f..80f) return it
        }
        val ctx = context ?: return null
        val intent =
            runCatching {
                ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull() ?: return null
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return if (tenths > 0) tenths / 10f else null
    }
}
