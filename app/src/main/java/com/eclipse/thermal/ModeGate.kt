package com.eclipse.thermal

/** 仅在主线程调用。 */
internal class ModeGate(private val now: () -> Long) {
    private var until = 0L

    fun remainingMillis() = (until - now()).coerceAtLeast(0L)

    private var active = false

    fun begin(id: String, current: String, needsRestore: Boolean = false): Boolean {
        if (
            active ||
                remainingMillis() > 0L ||
                (id == current && id != "factory" && !(id == "official" && needsRestore))
        )
            return false
        active = true
        return true
    }

    fun finish(success: Boolean = false) {
        if (success) until = now() + 5000L
        active = false
    }
}
