package com.t0x5.thermal

fun main() {
    val navBottoms = listOf(0f, 20f, 24f, 48f)
    for (nav in navBottoms) {
        // Floating dock overlays full-height content.
        val rFloat = DockMetrics.reserve(true, true, nav)
        val dockTop = DockMetrics.dockOccupied(nav, true)
        check(dockTop >= nav) { "Floating dock must stay above navigation bar (nav=$nav)" }
        // Editor uses LocalDockSpace alone (base padding = 0); it must clear the dock top.
        check(rFloat >= dockTop + 12f) { "Editor reserve too small for nav=$nav: $rFloat vs $dockTop" }
        // Scroll pages add 16.dp base padding on top of LocalDockSpace.
        check(16f + rFloat >= dockTop + 28f - 0.001f) { "Page reserve drifted (nav=$nav)" }

        // Non-floating bar rendered in overlay slot (blur bar).
        val rBar = DockMetrics.reserve(true, false, nav)
        val barTop = DockMetrics.dockOccupied(nav, false)
        check(barTop == DockMetrics.BAR_HEIGHT + nav) { "Bar height mismatch (nav=$nav)" }
        check(rBar >= barTop + 12f) { "Bar reserve too small for nav=$nav" }

        val sb = DockMetrics.snackbarReserve(rFloat, nav)
        check(sb >= 0f && sb <= rFloat)
    }
    check(DockMetrics.reserve(false, true, 24f) == 0f)
    check(DockMetrics.reserve(false, false, 24f) == 0f)
    check(DockMetrics.dockBottomMargin(0f, false) == 0f)
    println("OK: dock bottom margin, overlay reserve, bar reserve and snackbar offset consistent for gesture & 3-button nav")
}
