package com.t0x5.thermal

/**
 * Pure bottom-dock geometry in dp so dock placement, list bottom reserve and snackbar offset
 * always come from one formula. No Compose imports so it can be checked with plain kotlinc.
 */
internal object DockMetrics {
    const val FLOATING_HEIGHT = 64f
    const val BAR_HEIGHT = 68f

    /** Distance from physical screen bottom to the bottom edge of a floating dock. */
    fun dockBottomMargin(navBottom: Float, floating: Boolean): Float =
        when {
            !floating -> 0f
            navBottom > 0f -> navBottom + 8f
            else -> 16f
        }

    /** Total height occupied by the dock measured from the physical screen bottom. */
    fun dockOccupied(navBottom: Float, floating: Boolean): Float =
        if (floating) FLOATING_HEIGHT + dockBottomMargin(navBottom, true) else BAR_HEIGHT + navBottom

    /** Extra bottom space (dp) exposed to pages via LocalDockSpace when the dock overlays content. */
    fun reserve(overlay: Boolean, floating: Boolean, navBottom: Float): Float =
        if (!overlay) 0f else dockOccupied(navBottom, floating) + 12f

    /** Scaffold already lifts the snackbar by content bottom insets; keep the remaining lift. */
    fun snackbarReserve(reserve: Float, navBottom: Float): Float =
        (reserve - navBottom).coerceAtLeast(0f)
}
