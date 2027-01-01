package com.t0x5.thermal

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process

/**
 * Exported Binder bridge used by the LSPosed fusion-center hook.
 *
 * The app stays the single BLE owner; the hook runs in com.milink.service and only
 * reads state snapshots / sends control commands through this service.
 */
class CoolerBridgeService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    private val binder =
        object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                when (code) {
                    FusionIpc.CODE_GET_STATE -> {
                        reply?.writeBundle(buildState())
                        return true
                    }
                    FusionIpc.CODE_COMMAND -> {
                        val cmd = data.readInt()
                        val a = data.readInt()
                        val b = data.readInt()
                        val c = data.readInt()
                        handler.post { handleCommand(cmd, a, b, c) }
                        reply?.writeInt(1)
                        return true
                    }
                }
                return super.onTransact(code, data, reply, flags)
            }
        }

    override fun onCreate() {
        super.onCreate()
        CoolerRepository.init(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (!isAllowedCaller()) return null
        CoolerRepository.init(applicationContext)
        return binder
    }

    private fun isAllowedCaller(): Boolean {
        val uid = Binder.getCallingUid()
        if (uid == Process.SYSTEM_UID || uid == 0) return true
        val packages =
            runCatching { packageManager.getPackagesForUid(uid)?.toList() }.getOrNull()
                ?: return false
        return packages.any { it == "com.milink.service" || it == packageName }
    }

    private fun handleCommand(cmd: Int, a: Int, b: Int, c: Int) {
        when (cmd) {
            FusionIpc.CMD_ENSURE_CONNECTED -> CoolerRepository.ensureConnected()
            FusionIpc.CMD_DISCONNECT -> CoolerRepository.disconnect()
            FusionIpc.CMD_APPLY_SMART -> CoolerRepository.applySmart(a)
            FusionIpc.CMD_APPLY_FIXED -> CoolerRepository.applyFixed(a)
            FusionIpc.CMD_APPLY_EXPERT -> CoolerRepository.applyExpert(a, b)
            FusionIpc.CMD_TOGGLE_FREEZE -> CoolerRepository.toggleFreeze()
            FusionIpc.CMD_SET_FREEZE -> CoolerRepository.setFreeze(a != 0)
            FusionIpc.CMD_SET_LED_POWER -> CoolerRepository.setLedPower(a != 0)
            FusionIpc.CMD_SET_LED_EFFECT -> CoolerRepository.setLedEffect(a, b)
            FusionIpc.CMD_SET_TIMER -> CoolerRepository.setTimedShutdown(a != 0, b != 0, c)
            FusionIpc.CMD_CYCLE_MODE -> CoolerRepository.cycleMode()
        }
    }

    private fun buildState(): Bundle {
        val st = CoolerRepository.state.value
        val status = st.status
        val bundle = Bundle()
        val connState =
            when {
                st.connected -> 3
                st.connecting -> 2
                st.scanning -> 1
                else -> 0
            }
        bundle.putInt(FusionIpc.K_CONN_STATE, connState)
        val fusionName =
            st.customName.ifBlank {
                st.deviceName.ifBlank { "Flydigi B8X" }
            }
        bundle.putString(FusionIpc.K_DISPLAY_NAME, fusionName)
        bundle.putString(FusionIpc.K_DEVICE_NAME, st.deviceName)
        bundle.putString(FusionIpc.K_MAC, st.mac)
        bundle.putBoolean(FusionIpc.K_HAS_TELEMETRY, st.connected && status != null)
        bundle.putString(FusionIpc.K_ERROR, st.error ?: "")
        if (status != null) {
            bundle.putFloat(FusionIpc.K_COLD_TEMP, status.coldTempC)
            bundle.putInt(FusionIpc.K_HOT_TEMP, status.hotTempC)
            bundle.putInt(FusionIpc.K_RUN_MODE, status.runMode)
            bundle.putInt(
                FusionIpc.K_SMART_PRESET,
                CoolerProtocol.smartPresetIndex(status) ?: 0,
            )
            bundle.putInt(
                FusionIpc.K_FIXED_PRESET,
                CoolerProtocol.fixedPresetIndex(status) ?: 0,
            )
            bundle.putBoolean(FusionIpc.K_FREEZE, status.freezeOn)
            bundle.putInt(FusionIpc.K_POWER_TIER, status.powerTier)
            bundle.putInt(FusionIpc.K_COLD_LEVEL, status.coldLevel)
            bundle.putInt(FusionIpc.K_COLD_RUN, status.coldOutput)
            bundle.putInt(FusionIpc.K_WIND_LEVEL, status.windLevel)
            bundle.putInt(FusionIpc.K_WIND_RUN, status.windDuty)
            bundle.putInt(FusionIpc.K_COLD_OUTPUT, status.coldOutput)
            bundle.putInt(FusionIpc.K_WIND_DUTY, status.windDuty)
            bundle.putInt(FusionIpc.K_RPM, status.fanRpm)
            bundle.putInt(FusionIpc.K_TARGET_TEMP, status.targetTemp)
            bundle.putInt(FusionIpc.K_QUICK_SWITCH, status.quickSwitch)
            bundle.putBoolean(FusionIpc.K_LED_ENABLED, status.lightOn)
            bundle.putInt(FusionIpc.K_LED_MODE, status.ledType)
            bundle.putInt(FusionIpc.K_FLAGS, status.flags)
            bundle.putBoolean(FusionIpc.K_TIMED_ON, status.timedOn)
            bundle.putBoolean(FusionIpc.K_TIMED_REPEAT, status.timedRepeat)
            bundle.putInt(FusionIpc.K_COUNTDOWN, status.countdown)
        }
        bundle.putLong(FusionIpc.K_LAST_UPDATE, System.currentTimeMillis())
        return bundle
    }
}
