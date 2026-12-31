package com.t0x5.thermal

fun main() {
    check(UpdateVersion.newer("v1.2.16", "v1.2.15"))
    check(!UpdateVersion.newer("v1.2.15", "v1.2.15"))
    check(!UpdateVersion.newer("1.2.12", "v1.2.15"))
    check(UpdateVersion.newer("1.3.0", "v1.2.15"))
    check(UpdateVersion.newer("v1.2.15.1", "v1.2.15"))
    check(!UpdateVersion.newer("v1.2", "v1.2.0"))

    check(UpdateVersion.cargo("[package]\nname = \"eclipse\"\nversion = \"1.2.16\"\n") == "1.2.16")
    check(UpdateVersion.cargo("version = \"not-a-version\"") == null)
    check(UpdateVersion.cargo("no version here") == null)

    val own = "https://github.com/T0X5/Eclipse-Thermal-T/releases"
    check(UpdateVersion.releaseTag(own, own) == null)
    val up = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android/releases"
    check(UpdateVersion.releaseTag(up, "$up/tag/v1.2.12") == "v1.2.12")
    check(UpdateVersion.releaseTag(up, "$up/tag/not-a-tag") == null)

    check(UpdateVersion.display("1.2.16") == "v1.2.16")
    check(UpdateVersion.display("v1.2.16") == "v1.2.16")
    println("OK: version comparison, Cargo.toml parsing, release redirect parsing and display")
}
