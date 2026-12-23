package com.eclipse.thermal

fun main() {
    var now = 100L
    val gate = ModeGate { now }
    check(!gate.begin("pro", "pro"))
    check(gate.begin("cool", "pro"))
    for (stage in listOf("prepare", "write", "restart", "status", "recovery")) {
        repeat(100) {
            for (id in listOf("cool", "pro", "extreme", "danger", "official")) check(
                !gate.begin(id, "pro")
            ) {
                stage
            }
        }
    }
    gate.finish()
    check(!gate.begin("cool", "cool"))
    check(gate.begin("official", "cool"))
    gate.finish()
    check(!gate.begin("official", "official"))
    check(gate.begin("official", "official", needsRestore = true))
    check(!gate.begin("cool", "official"))
    gate.finish()
    check(gate.begin("pro", "official"))
    gate.finish(success = true)
    val completed = now
    for (elapsed in listOf(0L, 999L, 1000L, 4999L)) {
        now = completed + elapsed
        check(gate.remainingMillis() == 5000L - elapsed)
        for (id in listOf("cool", "pro", "danger", "extreme", "official", "factory")) check(
            !gate.begin(id, "pro", true)
        )
    }
    now = completed + 5000
    check(gate.remainingMillis() == 0L && gate.begin("cool", "pro"))
    gate.finish()
    check(gate.begin("extreme", "pro"))
    println(
        "OK: six entries blocked before 5000ms, accepted at 5000ms, failed attempt allows retry"
    )
    println("OK: same mode ignored, 2500 busy taps discarded, retry after release")
}
