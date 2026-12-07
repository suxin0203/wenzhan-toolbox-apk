package com.wenzhan.toolbox.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.data.AppStore

/**
 * 蓝牙电量组件自动刷新服务：按设置间隔循环「短扫描 → 推送组件」。
 * 间隔=0 时自停；进程被杀后由 APP 启动/组件广播恢复。熄屏期间系统压制后台扫描，
 * 那段时间拿不到广播会静默保留组件旧值，亮屏自动恢复。
 */
class BleWidgetService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    // 固定节拍:每 interval 秒发一轮异步扫描(扫描不阻塞下一拍,窗口=interval-0.5s)
    private val round = object : Runnable {
        override fun run() {
            val interval = AppStore.bleWidgetIntervalSec
            if (interval <= 0) {
                stopSelf()
                return
            }
            handler.postDelayed(this, interval * 1000L)
            BleWidget.scanAndPush(
                applicationContext,
                windowMs = (interval * 1000L - 500L).coerceIn(1500L, 5000L),
                showErrors = false,
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // v0.7.1 渠道迁移:IMPORTANCE_MIN 让通知不挂状态栏图标只沉入抽屉;渠道重要性创建后不可改,须换新 ID 并删旧渠道
        nm.deleteNotificationChannel(OLD_CHANNEL_ID)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "蓝牙组件刷新", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            }
        )
        val contentIntent = android.app.PendingIntent.getActivity(
            this,
            0,
            android.content.Intent(this, com.wenzhan.toolbox.MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle("蓝牙电量组件刷新中")
            .setContentText("按设定间隔自动扫描电量 · 点击打开")
            .setContentIntent(contentIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        handler.post(round)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val OLD_CHANNEL_ID = "ble_widget_refresh"
        private const val CHANNEL_ID = "ble_widget_refresh_v2"
        private const val NOTIF_ID = 1002

        fun start(context: Context) {
            context.startForegroundService(Intent(context, BleWidgetService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BleWidgetService::class.java))
        }
    }
}
