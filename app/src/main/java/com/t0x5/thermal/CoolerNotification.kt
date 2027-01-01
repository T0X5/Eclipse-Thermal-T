package com.t0x5.thermal

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import java.util.Locale

internal object CoolerNotification {
    const val CHANNEL_ID = "cooler_live"
    const val NOTIFICATION_ID = 0x8B8
    const val ACTION_CONNECT = "com.t0x5.thermal.COOLER_CONNECT"
    const val ACTION_DISCONNECT = "com.t0x5.thermal.COOLER_DISCONNECT"
    const val ACTION_CYCLE_MODE = "com.t0x5.thermal.COOLER_CYCLE_MODE"
    const val ACTION_TOGGLE_FREEZE = "com.t0x5.thermal.COOLER_TOGGLE_FREEZE"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "散热器实时活动",
                NotificationManager.IMPORTANCE_LOW,
            )
                .apply {
                    description = "散热器温度、转速与快捷控制"
                    setShowBadge(false)
                }
        nm.createNotificationChannel(channel)
    }

    @SuppressLint("NewApi")
    fun build(context: Context, state: CoolerState, progressOverride: Int? = null): Notification {
        ensureChannel(context)
        val status = state.status
        val name = state.displayName
        val temp =
            status?.let { String.format(Locale.US, "%.1f", it.coldTempC) } ?: "—"
        val title = if (state.connected) "$name · ${temp}°C" else name
        val text =
            if (state.connected && status != null) {
                "转速 ${status.fanRpm}RPM | ${status.modeName} | 制冷 ${status.coldLevel}"
            } else {
                "未连接 · 点击连接"
            }
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        fun action(action: String, label: String, code: Int): Notification.Action {
            val intent =
                Intent(context, CoolerActionReceiver::class.java).setAction(action)
            val pending =
                PendingIntent.getBroadcast(
                    context,
                    code,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            return Notification.Action.Builder(
                Icon.createWithResource(context, R.drawable.eclipse_mono),
                label,
                pending,
            )
                .build()
        }
        val builder =
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.eclipse_mono)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (state.connected) {
            builder
                .addAction(action(ACTION_DISCONNECT, "断开", 1))
                .addAction(action(ACTION_CYCLE_MODE, "模式", 2))
                .addAction(
                    action(
                        ACTION_TOGGLE_FREEZE,
                        if (status?.freezeOn == true) "退出超频" else "超频",
                        3,
                    )
                )
        } else {
            builder.addAction(action(ACTION_CONNECT, "连接", 1))
        }
        if (Build.VERSION.SDK_INT >= 36 && state.connected && status != null) {
            try {
                val progress =
                    (progressOverride
                            ?: ((status.fanRpm.coerceIn(0, 6000) * 100 + 5999) / 6000))
                        .coerceIn(0, 100)
                val color =
                    when {
                        status.freezeOn -> 0xFFFF3B30.toInt()
                        status.runMode == 1 -> 0xFF38BDF8.toInt()
                        status.runMode == 3 -> 0xFFA855F7.toInt()
                        else -> 0xFF34D399.toInt()
                    }
                val style =
                    Notification.ProgressStyle()
                        .setProgress(progress)
                        .addProgressSegment(
                            Notification.ProgressStyle.Segment(100).setColor(color)
                        )
                        .setStyledByProgress(true)
                builder.setStyle(style)
                builder.setRequestPromotedOngoing(true)
                builder.setShortCriticalText("${temp}°C")
            } catch (_: Throwable) {
            }
        }
        return builder.build()
    }
}
