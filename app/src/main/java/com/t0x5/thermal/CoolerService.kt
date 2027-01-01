package com.t0x5.thermal

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Foreground service that keeps the B8X live activity notification updated. */
class CoolerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var latestState: CoolerState = CoolerState()
    private var shownProgress = 0f
    private var lastProgress = -1

    override fun onCreate() {
        super.onCreate()
        CoolerRepository.init(this)
        CoolerNotification.ensureChannel(this)
        val notification =
            CoolerNotification.build(this, CoolerRepository.state.value)
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            else 0
        val started =
            runCatching {
                ServiceCompat.startForeground(
                    this,
                    CoolerNotification.NOTIFICATION_ID,
                    notification,
                    type,
                )
            }.isSuccess ||
                runCatching {
                    startForeground(CoolerNotification.NOTIFICATION_ID, notification)
                }.isSuccess
        if (!started) {
            stopSelf()
            return
        }
        latestState = CoolerRepository.state.value
        scope.launch {
            CoolerRepository.state.collect { state ->
                latestState = state
                val target = targetProgress(state)
                if (target == null) {
                    shownProgress = 0f
                    lastProgress = -1
                }
                postNotification(state, target?.let { shownProgress.roundToInt() })
            }
        }
        // Real fan-speed progress, smoothed between the 1 Hz device status frames.
        scope.launch {
            while (isActive) {
                delay(180)
                val state = latestState
                val target = targetProgress(state)
                if (target == null) {
                    continue
                }
                shownProgress += (target - shownProgress) * 0.22f
                if (abs(target - shownProgress) < 0.25f) shownProgress = target
                val progress = shownProgress.roundToInt().coerceIn(0, 100)
                if (progress != lastProgress) {
                    postNotification(state, progress)
                }
            }
        }
    }

    private fun targetProgress(state: CoolerState): Float? {
        val status = state.status ?: return null
        if (!state.connected) return null
        return (status.fanRpm.coerceIn(0, 6000) * 100f / 6000f)
    }

    private fun postNotification(state: CoolerState, progress: Int?) {
        if (progress != null) lastProgress = progress
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(
            CoolerNotification.NOTIFICATION_ID,
            CoolerNotification.build(this, state, progress),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
