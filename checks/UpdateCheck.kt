package com.t0x5.thermal

fun main() {
    // Fork version follows upstream base + v0.x minor / v1 major fork suffix.
    check(UpdateVersion.newer("v1.2.12-t0x5.v0.2", "v1.2.12-t0x5.v0.1"))
    check(!UpdateVersion.newer("v1.2.12-t0x5.v0.2", "v1.2.12-t0x5.v0.2"))
    check(UpdateVersion.newer("v1.2.12-t0x5.v0.10", "v1.2.12-t0x5.v0.9"))
    check(UpdateVersion.newer("v1.2.12-t0x5.v1", "v1.2.12-t0x5.v0.9"))
    check(UpdateVersion.newer("v1.2.12-t0x5.v1.1", "v1.2.12-t0x5.v1"))
    check(!UpdateVersion.newer("v1.2.12-t0x5.v1.0", "v1.2.12-t0x5.v1"))
    // Legacy bare serial maps to v0.x; explicit vN is a major fork version.
    check(!UpdateVersion.newer("v1.2.12-t0x5.v0.2", "v1.2.12-t0x5.v2"))
    check(!UpdateVersion.newer("v1.2.12-t0x5.v0.2", "v1.2.12-t0x5.2"))
    check(UpdateVersion.newer("v1.2.12-t0x5.v2", "v1.2.12-t0x5.1"))
    check(UpdateVersion.newer("v1.2.12-t0x5.v0.2", "v1.2.12-t0x5.1"))
    check(!UpdateVersion.newer("v1.2.13-t0x5.v0.1", "v1.2.12-t0x5.v9"))
    check(UpdateVersion.newer("v1.2.2-t0x5.v0.24", "v1.2.12-t0x5.v0.23"))
    check(!UpdateVersion.newer("v1.2.12-t0x5.v0.23", "v1.2.2-t0x5.v0.24"))
    check(!UpdateVersion.newer("v1.2.2-t0x5.v0.24", "v1.2.2-t0x5.v0.24"))
    check(UpdateVersion.sameBase("v1.2.2", "v1.2.2-t0x5.v0.24"))
    check(!UpdateVersion.sameBase("v1.2.2", "v1.2.12-t0x5.v0.23"))
    check(UpdateVersion.newer("v1.2.13", "v1.2.12-t0x5.v0.2"))
    check(!UpdateVersion.newer("v1.2.12", "v1.2.12-t0x5.v0.2"))
    check(UpdateVersion.newer("v1.2.12-t0x5.v0.2", "v1.2.12"))
    check(UpdateVersion.newer("v1.2.15.1", "v1.2.15"))
    check(!UpdateVersion.newer("v1.2", "v1.2.0"))

    // Upstream check compares the upstream base only.
    check(UpdateVersion.compareBase("v1.2.12", "v1.2.12-t0x5.v0.2") == 0)
    check(UpdateVersion.compareBase("v1.2.13", "v1.2.12-t0x5.v0.2") > 0)
    check(UpdateVersion.compareBase("v1.2.12", "v1.2.13-t0x5.v0.2") < 0)
    check(UpdateVersion.compareBase("1.2.12", "v1.2.12") == 0)
    check(UpdateVersion.base("v1.2.12-t0x5.v0.2") == "v1.2.12")

    check(UpdateVersion.cargo("[package]\nname = \"eclipse\"\nversion = \"1.2.12-t0x5.v0.2\"\n") == "1.2.12-t0x5.v0.2")
    check(UpdateVersion.cargo("version = \"not-a-version\"") == null)
    check(UpdateVersion.cargo("no version here") == null)

    val own = "https://github.com/T0X5/Eclipse-Thermal-T/releases"
    check(UpdateVersion.updateUrl(own, "v1.2.12-t0x5.v0.23", true) == "$own/tag/v1.2.12-t0x5.v0.23")
    check(UpdateVersion.updateUrl(own, "v1.2.12-t0x5.v0.23", false) == own)
    check(UpdateVersion.updateUrl(own, null, true) == own)
    check(UpdateVersion.releaseTag(own, own) == null)
    val up = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android/releases"
    check(UpdateVersion.releaseTag(up, "$up/tag/v1.2.12") == "v1.2.12")
    check(UpdateVersion.releaseTag(own, "$own/tag/v1.2.12-t0x5.v0.2") == "v1.2.12-t0x5.v0.2")
    check(UpdateVersion.releaseTag(up, "$up/tag/not-a-tag") == null)

    check(UpdateVersion.display("1.2.12-t0x5.v0.2") == "v1.2.12-t0x5.v0.2")
    check(UpdateVersion.display("v1.2.12-t0x5.v0.2") == "v1.2.12-t0x5.v0.2")
    println("OK: base+fork version comparison, Cargo.toml parsing, release redirect parsing and display")
}
