import com.t0x5.thermal.CoolerHistory
import com.t0x5.thermal.CoolerSample

private fun assertEq(name: String, actual: Any?, expected: Any?) {
    if (actual != expected) error("$name: expected=$expected actual=$actual")
}

fun main() {
    val hour = 60L * 60 * 1000
    val now = 1_800_000_000_000L
    val samples =
        listOf(
            CoolerSample(now - 25 * hour, 20f),
            CoolerSample(now - 23 * hour, 15f),
            CoolerSample(now - 9 * hour, 10f),
            CoolerSample(now - 1 * hour, 5f),
            CoolerSample(now - 5_000, 4.5f),
        )
    val pruned = CoolerHistory.prune(samples, now)
    assertEq("prune drops 25h sample", pruned.size, 4)
    assertEq("prune keeps newest", pruned.last().tempC, 4.5f)
    assertEq("2h window", CoolerHistory.window(pruned, now, 2 * hour).map { it.tempC }, listOf(5f, 4.5f))
    assertEq("10h window", CoolerHistory.window(pruned, now, 10 * hour).size, 3)
    assertEq("24h window", CoolerHistory.window(pruned, now, 24 * hour).size, 4)

    val many = (0 until 1000).map { CoolerSample(now - (1000 - it) * 10_000L, it.toFloat()) }
    val dec = CoolerHistory.decimate(many, 100)
    check(dec.size <= 101) { "decimate should stay near maxPoints, got ${dec.size}" }
    assertEq("decimate keeps first", dec.first().timeMs, many.first().timeMs)
    assertEq("decimate keeps last", dec.last().timeMs, many.last().timeMs)

    val round = CoolerHistory.parseLine(CoolerHistory.encode(CoolerSample(12345L, -3.5f)))
    assertEq("encode/parse roundtrip", round, CoolerSample(12345L, -3.5f))
    val round3 =
        CoolerHistory.parseLine(
            CoolerHistory.encode(CoolerSample(12345L, -3.5f, 38.25f, 32.5f))
        )
    assertEq("encode/parse CPU+battery roundtrip", round3, CoolerSample(12345L, -3.5f, 38.25f, 32.5f))
    assertEq(
        "legacy two-field line",
        CoolerHistory.parseLine("12345,-3.5"),
        CoolerSample(12345L, -3.5f),
    )
    assertEq(
        "drops legacy 105C trip CPU reading",
        CoolerHistory.parseLine("12345,-3.5,105.0,30.0"),
        CoolerSample(12345L, -3.5f, null, 30.0f),
    )
    assertEq("invalid line", CoolerHistory.parseLine("garbage"), null)
    assertEq("label", CoolerHistory.label(10), "近 10 小时")
    assertEq("labelMinutes 15", CoolerHistory.labelMinutes(15), "近 15 分钟")
    assertEq("labelMinutes 600", CoolerHistory.labelMinutes(600), "近 10 小时")
    assertEq("labelMinutes 1440", CoolerHistory.labelMinutes(1440), "近 24 小时")
    assertEq("niceBounds wide", CoolerHistory.niceBounds(-9.8f, 90.2f), -20f to 100f)
    assertEq("niceBounds narrow", CoolerHistory.niceBounds(4f, 5f), 2f to 8f)
    assertEq("niceBounds bad input", CoolerHistory.niceBounds(Float.NaN, 10f), 0f to 40f)
    val bounded = CoolerHistory.niceBounds(26.3f, 31.7f)
    check(bounded.first <= 26.3f && bounded.second >= 31.7f) { "niceBounds must cover range: $bounded" }
    assertEq("niceTicks wide", CoolerHistory.niceTicks(-20f, 110f), listOf(0f, 50f, 100f))
    assertEq("niceTicks small", CoolerHistory.niceTicks(0f, 10f), listOf(0f, 5f, 10f))
    assertEq("niceTicks battery", CoolerHistory.niceTicks(25f, 35f), listOf(25f, 30f, 35f))
    val segSamples =
        listOf(
            CoolerSample(0, 1f),
            CoolerSample(10_000, 2f),
            CoolerSample(20_000, 3f),
            CoolerSample(180_000, 4f),
            CoolerSample(190_000, 5f),
        )
    val decimated = CoolerHistory.decimateSegments(segSamples, 2)
    assertEq("segmented decimate keeps 4 points", decimated.size, 4)
    assertEq("segmented decimate first", decimated.first().timeMs, 0L)
    assertEq("segmented decimate seg2 first", decimated[2].timeMs, 180_000L)
    assertEq("segmented decimate last", decimated.last().timeMs, 190_000L)
    check(decimated[1].timeMs < decimated[2].timeMs) { "segments must stay separated" }
    println("OK: cooler history prune/window/decimate/persist codec")
}
