package com.t0x5.thermal

fun main() {
    fun hex(bytes: ByteArray): String =
        bytes.joinToString(" ") { String.format("%02X", it.toInt() and 0xFF) }

    // Sample status frame from the B9X protocol notes (same Group E layout as B8X).
    val sample =
        byteArrayOf(
            0x13, 0x00, 0x02, 0x91.toByte(), 0x28, 0x00, 0x06, 0x08, 0x04, 0x2A,
            0x2D, 0xC9.toByte(), 0x25, 0x32, 0xFF.toByte(), 0x0C, 0x01, 0x03, 0x00, 0x00,
        )
    val s = CoolerProtocol.parseStatus(sample) ?: error("status frame did not parse")
    check(s.runMode == 0)
    check(s.powerTier == 2)
    check(s.coldLevel == 145)
    check(s.windLevel == 4000)
    check(s.targetTemp == 6)
    check(s.coldTempC == 8.4f)
    check(s.hotTempC == 42)
    check(s.coldOutput == 45)
    check(s.windDuty == 201)
    check(s.fanRpm == 3750)
    check(s.lightOn)
    check(s.ledType == 0x0C)
    check(s.quickSwitch == 1)
    check(s.flags == 0x03)
    check(s.countdown == 0)
    check(!s.freezeOn)

    fun withTemp(hi: Int, dec: Int): CoolerStatus {
        val f = sample.copyOf()
        f[7] = hi.toByte()
        f[8] = dec.toByte()
        return CoolerProtocol.parseStatus(f)!!
    }
    check(withTemp(0xFB, 1).coldTempC == -5.1f)
    check(withTemp(0xF8, 4).coldTempC == -8.4f)
    check(withTemp(6, 1).coldTempC == 6.1f)
    check(CoolerProtocol.parseStatus(ByteArray(10)) == null)
    check(CoolerProtocol.parseStatus(ByteArray(20)) == null)

    check(hex(CoolerProtocol.smartPreset(0)) == "20 00 91 28 00 06 5C 28 00")
    check(hex(CoolerProtocol.smartPreset(1)) == "20 00 9B 2D 00 02 5C 28 00")
    check(hex(CoolerProtocol.smartPreset(2)) == "20 00 AF 39 00 00 5C 28 00")
    check(hex(CoolerProtocol.fixedPreset(0)) == "20 01 91 28 00 00 5C 28 00")
    check(hex(CoolerProtocol.fixedPreset(1)) == "20 01 9B 2D 00 00 5C 28 00")
    check(hex(CoolerProtocol.fixedPreset(2)) == "20 01 AF 39 00 00 5C 28 00")
    check(hex(CoolerProtocol.expert(10, 5000)) == "20 03 AF 32 00 0A 00 00 00")
    check(hex(CoolerProtocol.expert(0, 9999)) == "20 03 AF 37 00 01 00 00 00")
    check(hex(CoolerProtocol.freeze(true)) == "26 01 00 00")
    check(hex(CoolerProtocol.freeze(false)) == "26 00 00 00")
    check(hex(CoolerProtocol.handshake()) == "A5 A0 00 00")
    check(hex(CoolerProtocol.queryState()) == "13")
    check(hex(CoolerProtocol.queryLed()) == "51 00")
    check(hex(CoolerProtocol.queryTimer()) == "61")
    check(hex(CoolerProtocol.queryMac()) == "24 00")

    check(s.modeName == "智能变频")
    check(s.powerLabel == "30W")
    check(s.coldIntensity == "弱")
    check(CoolerProtocol.isFlydigiName("Flydigi B8X"))
    check(CoolerProtocol.isFlydigiName("Flydigi B9X"))
    check(!CoolerProtocol.isFlydigiName("Other Cooler"))
    check(CoolerProtocol.friendlyName("Flydigi B8X") == "B8X")
    check(CoolerProtocol.friendlyName("Flydigi B9X") == "B9X")

    check(CoolerProtocol.smartPresetIndex(s) == 0)
    val fixed = s.copy(runMode = 1, coldLevel = 155, windLevel = 4500)
    check(CoolerProtocol.fixedPresetIndex(fixed) == 1)
    check(CoolerProtocol.fixedPresetIndex(s) == null)

    check(hex(CoolerProtocol.ledPower(true)) == "10 FF")
    check(hex(CoolerProtocol.ledPower(false)) == "10 00")
    check(hex(CoolerProtocol.ledSelection(0x03)).startsWith("50 03 00"))
    check(CoolerProtocol.ledSelection(0x03)[19].toInt() and 0xFF == 0x53)
    val led = CoolerProtocol.ledConfig(0x0B, 80)
    check(led.size == 1)
    val f = led.first()
    check(f[0].toInt() and 0xFF == 0x50)
    check(f[1].toInt() and 0xFF == 0x0B)
    check(f[3].toInt() and 0xFF == 1)
    check(f[4].toInt() and 0xFF == 1)
    check(f[5].toInt() and 0xFF == 0xFF)
    check(f[6].toInt() and 0xFF == 0xFF)
    check(f[7].toInt() and 0xFF == 0xFF)
    check(f[17].toInt() and 0xFF == 80)
    var sum = 0
    for (i in 0..18) sum += f[i].toInt() and 0xFF
    check((f[19].toInt() and 0xFF) == (sum and 0xFF))
    val multi = CoolerProtocol.ledConfig(0x06, 100)
    check(multi.size == 2)
    check(multi[0][4].toInt() and 0xFF == 1)
    check(multi[1][4].toInt() and 0xFF == 2)
    check(hex(CoolerProtocol.timedShutdown(repeat = false, enable = true, minutes = 60)) == "60 00 01 00 3C")
    check(hex(CoolerProtocol.timedShutdown(repeat = true, enable = false, minutes = 1439)) == "60 01 00 05 9F")
    println("OK: B8X status decode, presets, freeze and query frames")
}
