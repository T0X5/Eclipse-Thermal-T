package com.eclipse.thermal

import kotlin.math.abs

fun main() {
    for (hz in listOf(60, 90, 120, 144)) {
        val d = DockMotion(0, 4)
        val dt = 1f / hz
        val single = DockMotion(0, 1)
        single.down(0)
        single.dragBy(2f)
        single.tick(dt)
        single.settle(0)
        repeat(hz * 2) { single.tick(dt) }
        check(!single.tick(dt) && single.fraction(false) == .5f && single.fraction(true) == .5f)
        d.down(0)
        repeat(hz) { d.tick(dt) }
        check(abs(56 * d.lensWidth(true) - 78f) < .01f && abs(56 * d.lensHeight(true) - 78f) < .01f)
        d.settle(0)
        repeat(hz) { d.tick(dt) }
        check(abs(d.lensWidth(true) - 1f) < .001f)
        d.down(3)
        repeat(hz / 10) { d.tick(dt) }
        d.settle(3)
        repeat(hz) {
            d.tick(dt)
            check(d.center.value in 0f..3.001f)
        }
        check(!d.tick(dt) && d.center.value == 3f && d.horizontal.value == 0f)
        d.down(3)
        repeat(hz / 2) {
            d.dragBy(-6f / hz)
            d.tick(dt)
        }
        val lag = abs(d.target - d.center.value)
        check(lag < .45f)
        d.settle(0)
        repeat(hz) { d.tick(dt) }
        check(!d.tick(dt) && d.center.value == 0f)
        d.down(0)
        d.dragBy(10f)
        check(d.target == 3f)
        d.dragBy(-10f)
        check(d.target == 0f)
        d.settle(0)
        repeat(hz) { d.tick(dt) }
        check(!d.tick(dt))
        println("$hz Hz; drag error at 6 tabs/s: $lag tabs; settle/cancel OK")
    }
}
