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
import kotlinx.coroutines.launch

/** Foreground service that keeps the B8X live activity notification updated. */
class CoolerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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
        scope.launch {
            CoolerRepository.state.collect { state ->
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(
                        this@CoolerService,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    return@collect
                }
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(
                    CoolerNotification.NOTIFICATION_ID,
                    CoolerNotification.build(this@CoolerService, state),
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
