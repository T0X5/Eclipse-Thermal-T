package com.t0x5.thermal

/** Pure helpers for update checks; no Android or Compose imports so kotlinc checks can run them. */
internal object UpdateVersion {
    /**
     * Upstream-following base version plus optional fork suffix, e.g.
     * `v1.2.12-t0x5.v0.2` (minor fork update) or `v1.2.12-t0x5.v1` (major).
     */
    val stable =
        Regex("[vV]?[0-9]+(?:\\.[0-9]+){1,3}(?:-[0-9A-Za-z]+(?:\\.[0-9A-Za-z]+)*)?")
    private val cargoVersion = Regex("""(?m)^\s*version\s*=\s*"([^"]+)"\s*$""")
    private val forkSerial = Regex("""(?i)^t0x5\.(v?)(\d+)(?:\.(\d+))?$""")

    /**
     * Fork version as [major, minor]: `t0x5.v0.2` -> [0, 2], `t0x5.v1` -> [1, 0].
     * Legacy serial forms without `v` (`t0x5.2`) are treated as `v0.2`.
     */
    private fun forkVersion(suffix: String?): List<Int>? {
        val m = forkSerial.find(suffix ?: return null) ?: return null
        val explicitV = m.groupValues[1].isNotEmpty()
        val first = m.groupValues[2].toInt()
        val second = m.groupValues[3].toIntOrNull() ?: 0
        return if (explicitV) listOf(first, second) else listOf(0, first)
    }

    data class Parsed(val base: List<Int>, val suffix: String?)

    fun parse(version: String): Parsed {
        require(stable.matches(version)) { "unsupported version: $version" }
        val body = version.trimStart('v', 'V')
        val dash = body.indexOf('-')
        val baseText = if (dash >= 0) body.substring(0, dash) else body
        val suffix = if (dash >= 0) body.substring(dash + 1) else null
        return Parsed(baseText.split('.').map { it.toInt() }, suffix)
    }

    /** Compares only the upstream-following numeric base, ignoring the fork suffix. */
    fun compareBase(remote: String, current: String): Int {
        val a = parse(remote).base
        val b = parse(current).base
        for (i in 0..3) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    /**
     * True when remote is newer for this fork: base numeric parts first, then the fork version
     * (`t0x5.v<major>.<minor>`, with legacy `t0x5.N` treated as `v0.N`).
     * A plain upstream base (no suffix) at the same base is not newer than a fork build.
     */
    fun newer(remote: String, current: String): Boolean {
        val base = compareBase(remote, current)
        if (base != 0) return base > 0
        val r = parse(remote).suffix
        val c = parse(current).suffix
        val rv = forkVersion(r)
        val cv = forkVersion(c)
        return when {
            rv != null && cv != null -> {
                val major = rv[0].compareTo(cv[0])
                if (major != 0) major > 0 else rv[1] > cv[1]
            }
            r == null -> false
            c == null -> true
            else -> r > c
        }
    }

    /** Normalized upstream base, e.g. `v1.2.12` for `v1.2.12-t0x5.v1`. */
    fun base(version: String): String = "v" + parse(version).base.joinToString(".")

    /** Reads [package] version from core/Cargo.toml text, rejecting non version strings. */
    fun cargo(text: String): String? =
        cargoVersion.find(text)?.groupValues?.getOrNull(1)?.takeIf { stable.matches(it) }

    /** Update dialog target: always a Releases download page, never the commit history. */
    fun updateUrl(releasesBase: String, tag: String?, release: Boolean): String =
        if (release && !tag.isNullOrBlank()) "$releasesBase/tag/$tag" else releasesBase

    /** Extracts a tag from a /releases/latest redirect, or null for the plain releases page. */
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
