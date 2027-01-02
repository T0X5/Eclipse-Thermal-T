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

    private fun compareForkSerial(rv: List<Int>, cv: List<Int>): Int {
        val major = rv[0].compareTo(cv[0])
        return if (major != 0) major else rv[1].compareTo(cv[1])
    }

    /**
     * True when remote is newer for this fork. Two fork builds (`t0x5...`) compare their own
     * suffix serial first because the prefix only mirrors upstream's version label (upstream
     * moved from v1.2.12 to v1.2.2). A plain upstream tag (no suffix) at the same base is not
     * newer than a fork build.
     */
    fun newer(remote: String, current: String): Boolean {
        val r = parse(remote).suffix
        val c = parse(current).suffix
        val rv = forkVersion(r)
        val cv = forkVersion(c)
        if (rv != null && cv != null) {
            val serialCmp = compareForkSerial(rv, cv)
            return if (serialCmp != 0) serialCmp > 0 else compareBase(remote, current) > 0
        }
        val base = compareBase(remote, current)
        if (base != 0) return base > 0
        return when {
            rv != null && cv == null && c == null -> true
            r == null -> false
            c == null -> true
            else -> r > c
        }
    }

    /** Whether two versions carry the exact same upstream base prefix (e.g. 1.2.2). */
    fun sameBase(remote: String, current: String): Boolean =
        parse(remote).base == parse(current).base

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
