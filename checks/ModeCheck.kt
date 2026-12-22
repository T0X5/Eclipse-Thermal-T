package com.eclipse.thermal

fun main() {
    val gate = ModeGate()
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
    println("OK: same mode ignored, 2500 busy taps discarded, retry after release")
}
