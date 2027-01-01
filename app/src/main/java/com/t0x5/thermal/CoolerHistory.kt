package com.t0x5.thermal

/** One timestamped cold-plate temperature sample. */
data class CoolerSample(val timeMs: Long, val tempC: Float)

/** Pure helpers for the persisted cooler temperature history. */
object CoolerHistory {
    const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    const val SAMPLE_INTERVAL_MS = 10_000L
    const val MAX_SAMPLES = 8640
    const val GAP_MS = 90_000L

    fun prune(samples: List<CoolerSample>, nowMs: Long): List<CoolerSample> =
        samples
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

    fun encode(sample: CoolerSample): String = "${sample.timeMs},${sample.tempC}"

    fun parseLine(line: String): CoolerSample? {
        val parts = line.trim().split(',')
        if (parts.size != 2) return null
        val time = parts[0].toLongOrNull() ?: return null
        val temp = parts[1].toFloatOrNull() ?: return null
        if (!temp.isFinite()) return null
        return CoolerSample(time, temp)
    }

    fun label(hours: Int): String = "近 $hours 小时"
}
