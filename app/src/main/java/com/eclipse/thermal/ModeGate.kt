package com.eclipse.thermal

/** 仅在主线程调用。 */
internal class ModeGate {
    private var active = false

    fun begin(id: String, current: String, needsRestore: Boolean = false): Boolean {
        if (active || (id == current && id != "factory" && !(id == "official" && needsRestore)))
            return false
        active = true
        return true
    }

    fun finish() {
        active = false
    }
}
