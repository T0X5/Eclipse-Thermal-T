package com.t0x5.thermal

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal data class CoolerDevice(val name: String, val mac: String, val rssi: Int)

internal data class CoolerState(
    val scanning: Boolean = false,
    val connecting: Boolean = false,
    val connected: Boolean = false,
    val deviceName: String = "",
    val customName: String = "",
    val mac: String = "",
    val rssi: Int = 0,
    val devices: List<CoolerDevice> = emptyList(),
    val status: CoolerStatus? = null,
    val temperatureHistory: List<CoolerSample> = emptyList(),
    val error: String? = null,
    val live: Boolean = false,
) {
    /** User custom name first, otherwise the advertised model name ("Flydigi B8X" -> "B8X"). */
    val displayName: String
        get() =
            customName.ifBlank {
                CoolerProtocol.friendlyName(deviceName).ifBlank { "飞智散热器" }
            }
}

/** App-scoped Flydigi cooler session (BLE transport + command helpers). */
internal object CoolerRepository {
    private val _state = MutableStateFlow(CoolerState())
    val state: StateFlow<CoolerState> = _state

    private var ble: CoolerBle? = null
    private var appContext: Context? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var scanTimeout: Runnable? = null
    private var dismissRunnable: Runnable? = null
    private var historyFile: File? = null
    private var lastSampleMs = 0L
    private var appendedSinceCompaction = 0
    private var autoConnectOnScan = false

    private const val DISMISS_DELAY_MS = 120_000L
    private const val SCAN_TIMEOUT_MS = 12_000L

    fun init(context: Context) {
        if (ble != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences("cooler", Context.MODE_PRIVATE)
        _state.value =
            _state.value.copy(
                customName = prefs.getString("custom_name", "") ?: "",
                mac = prefs.getString("last_mac", "") ?: "",
                deviceName = prefs.getString("last_name", "") ?: "",
            )
        loadHistory(ctx)
        val b = CoolerBle(ctx)
        b.listener =
            object : CoolerBle.Listener {
                override fun onScanState(scanning: Boolean, error: String?) {
                    if (!scanning) autoConnectOnScan = false
                    _state.value = _state.value.copy(scanning = scanning, error = error)
                    if (!scanning) cancelScanTimeout()
                }

                override fun onDevice(name: String, mac: String, rssi: Int) {
                    val old = _state.value.devices.filterNot { it.mac == mac }
                    _state.value =
                        _state.value.copy(
                            devices =
                                (old + CoolerDevice(name, mac, rssi))
                                    .sortedByDescending { it.rssi },
                            error = null,
                        )
                    if (autoConnectOnScan) {
                        autoConnectOnScan = false
                        cancelScanTimeout()
                        b.stopScan()
                        connect(mac)
                    }
                }

                override fun onConnecting() {
                    _state.value = _state.value.copy(connecting = true, error = null)
                }

                override fun onReady() {
                    val st = _state.value
                    appContext
                        ?.getSharedPreferences("cooler", Context.MODE_PRIVATE)
                        ?.edit()
                        ?.putString("last_mac", st.mac)
                        ?.putString("last_name", st.deviceName)
                        ?.apply()
                    cancelDismiss()
                    _state.value =
                        st.copy(
                            connecting = false,
                            connected = true,
                            error = null,
                        )
                    b.write(CoolerProtocol.handshake())
                    b.write(CoolerProtocol.queryLed())
                    b.write(CoolerProtocol.queryTimer())
                }

                override fun onDisconnected(error: String?) {
                    _state.value =
                        _state.value.copy(
                            connected = false,
                            connecting = false,
                            scanning = false,
                            status = null,
                            error = error,
                        )
                    scheduleDismissIfNeeded()
                }

                override fun onNotify(bytes: ByteArray) {
                    val status = CoolerProtocol.parseStatus(bytes) ?: return
                    cancelDismiss()
                    val now = System.currentTimeMillis()
                    var history = _state.value.temperatureHistory
                    if (now - lastSampleMs >= CoolerHistory.SAMPLE_INTERVAL_MS) {
                        val sample =
                            CoolerSample(
                                now,
                                status.coldTempC,
                                readCpuTemp(),
                                readBatteryTemp(),
                            )
                        history = CoolerHistory.prune(history + sample, now)
                        lastSampleMs = now
                        persistSample(sample, history)
                    }
                    _state.value =
                        _state.value.copy(
                            connected = true,
                            connecting = false,
                            status = status,
                            temperatureHistory = history,
                        )
                }

                override fun onError(message: String) {
                    _state.value =
                        _state.value.copy(connecting = false, error = message)
                }
            }
        ble = b
    }

    fun startScan() {
        _state.value = _state.value.copy(error = null, devices = emptyList())
        ble?.startScan()
        cancelScanTimeout()
        val timeout =
            Runnable {
                scanTimeout = null
                ble?.stopScan()
                _state.value = _state.value.copy(scanning = false)
            }
        scanTimeout = timeout
        handler.postDelayed(timeout, SCAN_TIMEOUT_MS)
    }

    private fun cancelScanTimeout() {
        scanTimeout?.let { handler.removeCallbacks(it) }
        scanTimeout = null
    }

    fun stopScan() {
        autoConnectOnScan = false
        cancelScanTimeout()
        ble?.stopScan()
    }

    fun connect(mac: String) {
        autoConnectOnScan = false
        val device = _state.value.devices.firstOrNull { it.mac == mac }
        if (device != null) {
            _state.value =
                _state.value.copy(
                    mac = mac,
                    deviceName = device.name,
                    rssi = device.rssi,
                    error = null,
                )
            appContext
                ?.getSharedPreferences("cooler", Context.MODE_PRIVATE)
                ?.edit()
                ?.putString("last_mac", mac)
                ?.putString("last_name", device.name)
                ?.apply()
        }
        cancelScanTimeout()
        ble?.connect(mac)
    }

    fun reconnect() {
        val st = _state.value
        if (st.mac.isNotEmpty()) connect(st.mac) else startScan()
    }

    /** Connect to the remembered cooler, or scan and take the first Flydigi device. */
    fun ensureConnected() {
        val st = _state.value
        if (st.connected || st.connecting) return
        if (st.scanning) {
            autoConnectOnScan = true
            return
        }
        if (st.mac.isNotEmpty()) {
            connect(st.mac)
            return
        }
        autoConnectOnScan = true
        startScan()
    }

    fun disconnect() {
        autoConnectOnScan = false
        ble?.disconnect()
        scheduleDismissIfNeeded()
    }

    private fun loadHistory(ctx: Context) {
        val file = File(ctx.filesDir, "cooler_temp_history.csv")
        historyFile = file
        val now = System.currentTimeMillis()
        val loaded =
            runCatching {
                if (file.exists()) {
                    file.readLines().mapNotNull(CoolerHistory::parseLine)
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
        val pruned = CoolerHistory.prune(loaded, now)
        _state.value = _state.value.copy(temperatureHistory = pruned)
        lastSampleMs = pruned.lastOrNull()?.timeMs ?: 0L
        if (loaded.size != pruned.size) {
            ioScope.launch { runCatching { writeHistory(pruned) } }
        }
    }

    private fun readCpuTemp(): Float? {
        val zones =
            File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
                ?: return null
        for (zone in zones) {
            val type =
                runCatching { File(zone, "type").readText().trim() }.getOrNull() ?: continue
            if (!type.contains("cpu", true) &&
                !type.contains("soc", true) &&
                !type.contains("tsens", true) &&
                !type.contains("ap", true)
            ) {
                continue
            }
            val raw =
                runCatching { File(zone, "temp").readText().trim().toInt() }.getOrNull()
                    ?: continue
            if (raw > 0) return raw / 1000f
        }
        return null
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun readBatteryTemp(): Float? {
        val ctx = appContext ?: return null
        val intent =
            runCatching {
                ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull() ?: return null
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return if (tenths > 0) tenths / 10f else null
    }

    private fun persistSample(sample: CoolerSample, all: List<CoolerSample>) {
        val file = historyFile ?: return
        ioScope.launch {
            runCatching {
                file.appendText(CoolerHistory.encode(sample) + "\n")
                appendedSinceCompaction++
                if (appendedSinceCompaction >= 600) {
                    appendedSinceCompaction = 0
                    writeHistory(all)
                }
            }
        }
    }

    private fun writeHistory(samples: List<CoolerSample>) {
        val file = historyFile ?: return
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(samples.joinToString("\n") { CoolerHistory.encode(it) })
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun setCustomName(name: String) {
        val clean = name.trim()
        appContext
            ?.getSharedPreferences("cooler", Context.MODE_PRIVATE)
            ?.edit()
            ?.putString("custom_name", clean)
            ?.apply()
        _state.value = _state.value.copy(customName = clean)
    }

    private fun send(frame: ByteArray) {
        ble?.write(frame)
    }

    private fun updateStatus(transform: (CoolerStatus) -> CoolerStatus) {
        val status = _state.value.status ?: return
        _state.value = _state.value.copy(status = transform(status))
    }

    fun applySmart(index: Int) {
        val i = index.coerceIn(0, CoolerProtocol.smartPresets.lastIndex)
        val p = CoolerProtocol.smartPresets[i]
        updateStatus {
            it.copy(
                runMode = 0,
                targetTemp = p.targetTemp,
                coldLevel = p.coldOverclock,
                windLevel = p.windOverclock,
            )
        }
        send(CoolerProtocol.smartPreset(i))
    }

    fun applyFixed(index: Int) {
        val i = index.coerceIn(0, CoolerProtocol.fixedPresets.lastIndex)
        val p = CoolerProtocol.fixedPresets[i]
        updateStatus {
            it.copy(
                runMode = 1,
                coldLevel = p.cold,
                windLevel = p.wind,
            )
        }
        send(CoolerProtocol.fixedPreset(i))
    }

    fun applyExpert(target: Int, windMax: Int) {
        val t = target.coerceIn(1, 20)
        val w = windMax.coerceIn(4000, 5500)
        updateStatus {
            it.copy(runMode = 3, targetTemp = t, windLevel = w, coldLevel = 175)
        }
        send(CoolerProtocol.expert(t, w))
    }

    fun setFreeze(on: Boolean) {
        updateStatus { st ->
            val flags =
                if (on) st.flags or 0x80 else st.flags and 0x7F
            st.copy(flags = flags)
        }
        send(CoolerProtocol.freeze(on))
    }

    fun setLedPower(on: Boolean) {
        updateStatus { it.copy(lightOn = on) }
        send(CoolerProtocol.ledPower(on))
        if (on) send(CoolerProtocol.queryLed())
    }

    fun setLedEffect(effect: Int, brightness: Int) {
        updateStatus { it.copy(ledType = effect) }
        for (frame in CoolerProtocol.ledConfig(effect, brightness)) send(frame)
        send(CoolerProtocol.queryLed())
    }

    fun setTimedShutdown(repeat: Boolean, enable: Boolean, minutes: Int) {
        updateStatus { st ->
            var flags = st.flags and 0x0C.inv()
            if (enable) {
                flags = flags or 0x04
                if (repeat) flags = flags or 0x08
            }
            st.copy(flags = flags, countdown = if (enable) minutes.coerceIn(0, 1439) else 0)
        }
        send(CoolerProtocol.timedShutdown(repeat, enable, minutes))
    }

    fun cycleMode() {
        when (_state.value.status?.runMode) {
            0 -> applyFixed(0)
            1 -> applyExpert(10, 5000)
            else -> applySmart(0)
        }
    }

    fun toggleFreeze() {
        setFreeze(!(_state.value.status?.freezeOn ?: false))
    }

    fun setLive(context: Context, enabled: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        _state.value = _state.value.copy(live = enabled)
        if (enabled) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, CoolerService::class.java))
            if (!_state.value.connected) scheduleDismissIfNeeded()
        } else {
            cancelDismiss()
            ctx.stopService(Intent(ctx, CoolerService::class.java))
        }
    }

    private fun scheduleDismissIfNeeded() {
        if (!_state.value.live || _state.value.connected) return
        cancelDismiss()
        val runnable =
            Runnable {
                dismissRunnable = null
                val st = _state.value
                if (st.live && !st.connected) {
                    val ctx = appContext ?: return@Runnable
                    _state.value = st.copy(live = false)
                    ctx.stopService(Intent(ctx, CoolerService::class.java))
                }
            }
        dismissRunnable = runnable
        handler.postDelayed(runnable, DISMISS_DELAY_MS)
    }

    private fun cancelDismiss() {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        dismissRunnable = null
    }
}
