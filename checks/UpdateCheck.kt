package com.t0x5.thermal

fun main() {
    // Fork version follows upstream base + t0x5 serial.
    check(UpdateVersion.newer("v1.2.12-t0x5.2", "v1.2.12-t0x5.1"))
    check(!UpdateVersion.newer("v1.2.12-t0x5.1", "v1.2.12-t0x5.1"))
    check(!UpdateVersion.newer("v1.2.12-t0x5.9", "v1.2.12-t0x5.10"))
    check(UpdateVersion.newer("v1.2.13-t0x5.1", "v1.2.12-t0x5.9"))
    check(UpdateVersion.newer("v1.2.13", "v1.2.12-t0x5.9"))
    check(!UpdateVersion.newer("v1.2.12", "v1.2.12-t0x5.1"))
    check(UpdateVersion.newer("v1.2.12-t0x5.1", "v1.2.12"))
    check(UpdateVersion.newer("v1.2.15.1", "v1.2.15"))
    check(!UpdateVersion.newer("v1.2", "v1.2.0"))

    // Upstream check compares the upstream base only.
    check(UpdateVersion.compareBase("v1.2.12", "v1.2.12-t0x5.1") == 0)
    check(UpdateVersion.compareBase("v1.2.13", "v1.2.12-t0x5.1") > 0)
    check(UpdateVersion.compareBase("v1.2.12", "v1.2.13-t0x5.1") < 0)
    check(UpdateVersion.compareBase("1.2.12", "v1.2.12") == 0)
    check(UpdateVersion.base("v1.2.12-t0x5.1") == "v1.2.12")

    check(UpdateVersion.cargo("[package]\nname = \"eclipse\"\nversion = \"1.2.12-t0x5.1\"\n") == "1.2.12-t0x5.1")
    check(UpdateVersion.cargo("version = \"not-a-version\"") == null)
    check(UpdateVersion.cargo("no version here") == null)

    val own = "https://github.com/T0X5/Eclipse-Thermal-T/releases"
    check(UpdateVersion.releaseTag(own, own) == null)
    val up = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android/releases"
    check(UpdateVersion.releaseTag(up, "$up/tag/v1.2.12") == "v1.2.12")
    check(UpdateVersion.releaseTag(own, "$own/tag/v1.2.12-t0x5.1") == "v1.2.12-t0x5.1")
    check(UpdateVersion.releaseTag(up, "$up/tag/not-a-tag") == null)

    check(UpdateVersion.display("1.2.12-t0x5.1") == "v1.2.12-t0x5.1")
    check(UpdateVersion.display("v1.2.12-t0x5.1") == "v1.2.12-t0x5.1")
    println("OK: base+fork version comparison, Cargo.toml parsing, release redirect parsing and display")
}
