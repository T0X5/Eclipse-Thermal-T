package com.t0x5.thermal

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
    private var scanTimeout: Runnable? = null
    private var dismissRunnable: Runnable? = null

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
        val b = CoolerBle(ctx)
        b.listener =
            object : CoolerBle.Listener {
                override fun onScanState(scanning: Boolean, error: String?) {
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
                    _state.value =
                        _state.value.copy(
                            connected = true,
                            connecting = false,
                            status = status,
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
        cancelScanTimeout()
        ble?.stopScan()
    }

    fun connect(mac: String) {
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

    fun disconnect() {
        ble?.disconnect()
        scheduleDismissIfNeeded()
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

    fun applySmart(index: Int) = send(CoolerProtocol.smartPreset(index))

    fun applyFixed(index: Int) = send(CoolerProtocol.fixedPreset(index))

    fun applyExpert(target: Int, windMax: Int) = send(CoolerProtocol.expert(target, windMax))

    fun setFreeze(on: Boolean) = send(CoolerProtocol.freeze(on))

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
