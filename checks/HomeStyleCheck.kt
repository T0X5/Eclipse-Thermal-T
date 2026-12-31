package com.t0x5.thermal

import kotlin.math.abs

fun main() {
    check(HomeStyles.modes.map { it.tier } == listOf(1, 2, 3, 4))
    check(HomeStyles.modes.map { it.dark }.toSet().size == 4)
    check(HomeStyles.modes.map { it.light }.toSet().size == 4)
    check(HomeStyles.mode("cool")?.label == "清凉")
    check(HomeStyles.modeAccent("danger", true) != HomeStyles.modeAccent("danger", false))
    check(HomeStyles.modeAccent("danger", true) == 0xFFFF6A1F)
    check(HomeStyles.modeAccent("danger", false) == 0xFFD93A0F)
    check(HomeStyles.flameGradient.size == 3)
    check(HomeStyles.flameGradient.toSet().size == 3)
    check(HomeStyles.flameGradient.all { (it and 0xFF000000L) == 0xFF000000L })
    check(HomeStyles.mode("official") == null)

    check(HomeStyles.batteryColor(-1, true) == null)
    check(HomeStyles.batteryColor(0, true) == 0xFFFF453A)
    check(HomeStyles.batteryColor(0, false) == 0xFFD92D20)
    check(HomeStyles.batteryColor(100, true) == 0xFF34D399)
    check(HomeStyles.batteryColor(100, false) == 0xFF059669)
    check(HomeStyles.batteryColor(150, true) == 0xFF34D399)
    check(HomeStyles.batteryColor(25, true) == 0xFFFFAA0A)
    check(HomeStyles.batteryColor(50, true) == 0xFFEDD913)
    check(HomeStyles.batteryColor(50, false) == 0xFFCFB009)

    check(HomeStyles.chargingColor(true) == 0xFF38E1FF)
    check(HomeStyles.chargingColor(false) == 0xFF0EA5E9)
    check(HomeStyles.batteryDisplayColor(-1, true, true) == null)
    check(HomeStyles.batteryDisplayColor(50, false, true) == 0xFFEDD913)
    check(HomeStyles.batteryDisplayColor(50, true, true) == 0xFF38E1FF)
    check(HomeStyles.batteryDisplayColor(50, true, false) == 0xFF0EA5E9)
    check(HomeStyles.batteryDisplayColor(100, true, true) == 0xFF34D399)

    val colors = (0..100).map { HomeStyles.batteryColor(it, true)!! }
    check(colors.all { (it and 0xFF000000L) == 0xFF000000L })
    check((0 until 100).all { colors[it] != colors[it + 1] })
    fun diff(a: Long, b: Long): Int {
        var sum = 0
        for (shift in listOf(16, 8, 0)) {
            sum += abs(((a shr shift) and 0xFF).toInt() - ((b shr shift) and 0xFF).toInt())
        }
        return sum
    }
    val maxStep = (0 until 100).maxOf { diff(colors[it], colors[it + 1]) }
    check(maxStep < 30) { "battery gradient jumps too abruptly: $maxStep" }
    println("OK: level gradient (red->green), dedicated charging color, flame danger and tier mapping")
}
