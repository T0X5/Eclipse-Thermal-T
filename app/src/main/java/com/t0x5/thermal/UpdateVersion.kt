package com.t0x5.thermal

/** Pure helpers for update checks; no Android or Compose imports so kotlinc checks can run them. */
internal object UpdateVersion {
    val stable = Regex("[vV]?[0-9]+(?:\\.[0-9]+){1,3}")
    private val cargoVersion = Regex("""(?m)^\s*version\s*=\s*"([^"]+)"\s*$""")

    fun newer(remote: String, current: String): Boolean {
        fun parts(tag: String): List<Int> {
            require(stable.matches(tag))
            return tag.trimStart('v', 'V').split('.').map { it.toInt() }
        }
        val a = parts(remote)
        val b = parts(current)
        for (i in 0..3) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Reads [package] version from core/Cargo.toml text, rejecting non version strings. */
    fun cargo(text: String): String? =
        cargoVersion.find(text)?.groupValues?.getOrNull(1)?.takeIf { stable.matches(it) }

    /** Extracts a stable tag from a /releases/latest redirect, or null for the plain releases page. */
    fun releaseTag(baseReleases: String, location: String): String? {
        val prefix = "$baseReleases/tag/"
        if (!location.startsWith(prefix)) return null
        val tag =
            location
                .removePrefix(prefix)
                .substringBefore('?')
                .substringBefore('#')
                .trimEnd('/')
        return tag.takeIf { stable.matches(it) }
    }

    fun display(version: String): String =
        if (version.startsWith("v", ignoreCase = true)) "v" + version.substring(1) else "v$version"
}
