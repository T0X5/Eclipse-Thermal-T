package com.t0x5.thermal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CoolerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CoolerRepository.init(context)
        when (intent.action) {
            CoolerNotification.ACTION_CONNECT -> CoolerRepository.reconnect()
            CoolerNotification.ACTION_DISCONNECT -> CoolerRepository.disconnect()
            CoolerNotification.ACTION_CYCLE_MODE -> CoolerRepository.cycleMode()
            CoolerNotification.ACTION_TOGGLE_FREEZE -> CoolerRepository.toggleFreeze()
        }
    }
}
