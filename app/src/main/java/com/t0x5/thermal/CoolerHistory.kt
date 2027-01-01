package com.t0x5.thermal

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** One timestamped temperature sample (cold plate + host CPU / battery). */
data class CoolerSample(
    val timeMs: Long,
    val tempC: Float,
    val cpuC: Float? = null,
    val batteryC: Float? = null,
)

/** Pure helpers for the persisted cooler temperature history. */
object CoolerHistory {
    const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    const val SAMPLE_INTERVAL_MS = 10_000L
    const val MAX_SAMPLES = 8640
    const val GAP_MS = 90_000L

    fun prune(samples: List<CoolerSample>, nowMs: Long): List<CoolerSample> =
        samples
            .map { sanitize(it) }
            .filter { it.timeMs in (nowMs - MAX_AGE_MS)..nowMs }
            .sortedBy { it.timeMs }
            .takeLast(MAX_SAMPLES)

    fun window(samples: List<CoolerSample>, nowMs: Long, windowMs: Long): List<CoolerSample> =
        samples.filter { it.timeMs in (nowMs - windowMs)..nowMs }

    fun decimate(samples: List<CoolerSample>, maxPoints: Int): List<CoolerSample> {
        if (maxPoints < 2 || samples.size <= maxPoints) return samples
        val step = (samples.size + maxPoints - 1) / maxPoints
        val out = ArrayList<CoolerSample>(maxPoints + 1)
        var i = 0
        while (i < samples.size) {
            out.add(samples[i])
            i += step
        }
        val last = samples.last()
        if (out.last().timeMs != last.timeMs) out.add(last)
        return out
    }

    fun encode(sample: CoolerSample): String =
        "${sample.timeMs},${sample.tempC},${sample.cpuC ?: ""},${sample.batteryC ?: ""}"

    fun parseLine(line: String): CoolerSample? {
        val parts = line.trim().split(',')
        if (parts.size != 2 && parts.size != 4) return null
        val time = parts[0].toLongOrNull() ?: return null
        val temp = parts[1].toFloatOrNull() ?: return null
        if (!temp.isFinite()) return null
        val cpu =
            if (parts.size == 4 && parts[2].isNotBlank()) {
                parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
            } else {
                null
            }
        val battery =
            if (parts.size == 4 && parts[3].isNotBlank()) {
                parts[3].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
            } else {
                null
            }
        return sanitize(CoolerSample(time, temp, cpu, battery))
    }

    fun label(hours: Int): String = "近 $hours 小时"

    fun labelMinutes(minutes: Int): String =
        if (minutes >= 60 && minutes % 60 == 0) "近 ${minutes / 60} 小时"
        else "近 $minutes 分钟"

    /** Decimates each continuous segment separately so real recording gaps stay visible. */
    fun decimateSegments(samples: List<CoolerSample>, maxPoints: Int): List<CoolerSample> {
        if (maxPoints < 2 || samples.size <= maxPoints) return samples
        val out = ArrayList<CoolerSample>(maxPoints + 8)
        val step = (samples.size + maxPoints - 1) / maxPoints
        var segStart = 0
        for (i in 1..samples.size) {
            val broken =
                i == samples.size || samples[i].timeMs - samples[i - 1].timeMs > GAP_MS
            if (broken) {
                val end = i - 1
                var k = segStart
                while (k <= end) {
                    out.add(samples[k])
                    if (end - k < step) break
                    k += step
                }
                val last = samples[end]
                if (out.last().timeMs != last.timeMs) out.add(last)
                segStart = i
            }
        }
        return out
    }

    /** Round chart ticks (0/50/100 style) inside [lo, hi]. */
    fun niceTicks(lo: Float, hi: Float, target: Int = 3): List<Float> {
        val span = (hi - lo).coerceAtLeast(0.001f)
        val raw = span / target.coerceAtLeast(1)
        val magnitude = 10.0.pow(floor(log10(raw.toDouble()))).toFloat()
        val norm = raw / magnitude
        val step =
            when {
                norm <= 1f -> magnitude
                norm <= 2f -> 2f * magnitude
                norm <= 2.5f -> 2.5f * magnitude
                norm <= 5f -> 5f * magnitude
                else -> 10f * magnitude
            }
        val first = ceil((lo / step).toDouble() - 1e-4).toFloat() * step
        val ticks = ArrayList<Float>()
        var v = first
        var guard = 0
        while (v <= hi + step * 0.001f && guard < 20) {
            ticks.add(if (kotlin.math.abs(v) < step * 0.0001f) 0f else v)
            v += step
            guard++
        }
        if (ticks.isEmpty()) ticks.add((lo + hi) / 2f)
        return ticks
    }

    /** Rounds a combined temperature range out to readable 5-degree bounds for the unified chart. */
    fun niceBounds(minV: Float, maxV: Float): Pair<Float, Float> {
        if (!minV.isFinite() || !maxV.isFinite()) return 0f to 40f
        val span = (maxV - minV).coerceAtLeast(0f)
        if (span < 4f) {
            val mid = (minV + maxV) / 2f
            val lo = floor((mid - 2f) / 2f) * 2f
            val hi = ceil((mid + 2f) / 2f) * 2f
            return lo to hi
        }
        val pad = span * 0.08f
        val lo = floor((minV - pad) / 5f) * 5f
        val hi = ceil((maxV + pad) / 5f) * 5f
        return lo to maxOf(hi, lo + 5f)
    }

    /** Drops legacy trip-point readings (e.g. the fixed 105℃ CPU trip zone). */
    private fun sanitize(sample: CoolerSample): CoolerSample {
        val cpu = sample.cpuC?.takeIf { it in 10f..100f }
        val battery = sample.batteryC?.takeIf { it in 0f..80f }
        return if (cpu == sample.cpuC && battery == sample.batteryC) {
            sample
        } else {
            sample.copy(cpuC = cpu, batteryC = battery)
        }
    }
}
