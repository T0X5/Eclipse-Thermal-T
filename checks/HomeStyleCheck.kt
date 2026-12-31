package com.t0x5.thermal

fun main() {
    check(HomeStyles.modes.map { it.tier } == listOf(1, 2, 3, 4))
    check(HomeStyles.modes.map { it.dark }.toSet().size == 4)
    check(HomeStyles.modes.map { it.light }.toSet().size == 4)
    check(HomeStyles.mode("cool")?.label == "清凉")
    check(HomeStyles.modeAccent("danger", true) != HomeStyles.modeAccent("danger", false))
    check(HomeStyles.mode("official") == null)

    fun bandAt(v: Int) = HomeStyles.battery(v)?.min
    check(bandAt(-1) == null)
    check(bandAt(100) == 80)
    check(bandAt(80) == 80)
    check(bandAt(79) == 60)
    check(bandAt(60) == 60)
    check(bandAt(59) == 40)
    check(bandAt(40) == 40)
    check(bandAt(39) == 20)
    check(bandAt(20) == 20)
    check(bandAt(19) == 0)
    check(bandAt(0) == 0)
    check(HomeStyles.battery(150)?.min == 80)
    check(HomeStyles.batteryColor(42, true) == 0xFFFBBF24)
    check(HomeStyles.batteryColor(42, false) == 0xFFD97706)
    println("OK: four mode accents/tiers and five battery bands map correctly")
}
