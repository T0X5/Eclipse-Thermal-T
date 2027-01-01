package com.t0x5.thermal

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal data class CoolerState(
    val scanning: Boolean = false,
    val connecting: Boolean = false,
    val connected: Boolean = false,
    val deviceName: String = "B8X",
    val mac: String = "",
    val rssi: Int = 0,
    val status: CoolerStatus? = null,
    val error: String? = null,
    val live: Boolean = false,
)

/** App-scoped Flydigi B8X session (BLE transport + command helpers). */
internal object CoolerRepository {
    private val _state = MutableStateFlow(CoolerState())
    val state: StateFlow<CoolerState> = _state

    private var ble: CoolerBle? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        if (ble != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val b = CoolerBle(ctx)
        b.listener =
            object : CoolerBle.Listener {
                override fun onScanState(scanning: Boolean, error: String?) {
                    _state.value = _state.value.copy(scanning = scanning, error = error)
                }

                override fun onDevice(name: String, mac: String, rssi: Int) {
                    _state.value =
                        _state.value.copy(
                            scanning = false,
                            deviceName = "B8X",
                            mac = mac,
                            rssi = rssi,
                            error = null,
                        )
                    b.stopScan()
                    connect(mac)
                }

                override fun onConnecting() {
                    _state.value =
                        _state.value.copy(connecting = true, error = null)
                }

                override fun onReady() {
                    _state.value =
                        _state.value.copy(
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
                }

                override fun onNotify(bytes: ByteArray) {
                    val status = CoolerProtocol.parseStatus(bytes) ?: return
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
        _state.value = _state.value.copy(error = null)
        ble?.startScan()
    }

    fun stopScan() = ble?.stopScan()

    fun connect(mac: String) = ble?.connect(mac)

    fun disconnect() = ble?.disconnect()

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
        } else {
            ctx.stopService(Intent(ctx, CoolerService::class.java))
        }
    }
}
