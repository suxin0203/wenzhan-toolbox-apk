package com.wenzhan.toolbox.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 常驻监控前台服务：按设置间隔轮询电池详情，驱动常驻通知（一期形态）。
 * 悬浮胶囊与状态栏数字图标为二期增强，见 文档/后台常驻显示方案设计.md。
 */
class BatteryMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var ticking = false

    private val tick = object : Runnable {
        override fun run() {
            if (!ticking) return
            BatteryRepository.refresh()
            handler.postDelayed(this, AppStore.intervalSec * 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppStore.init(applicationContext)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "电池监控", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        startForegroundCompat()
        // 立即发一条当前状态通知，不等首轮网络数据（启动到首包可能十几秒）
        updateNotification(BatteryRepository.state.value)
        scope.launch {
            BatteryRepository.state.collect { updateNotification(it) }
        }
        ticking = true
        handler.post(tick)
        _running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        ticking = false
        _running.value = false
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val notification = buildNotification("监控已启动")
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            notification,
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun updateNotification(state: BatteryRepository.UiState) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification("", state))
    }

    private fun describe(state: BatteryRepository.UiState): Pair<String, String> = when {
        // 通知只展示三要素：电量、温度、压差（用户定稿），Pair(标题, 正文)
        state.expired -> Pair("电池 --%", "登录已失效")
        state.error != null -> Pair("电池 --%", "刷新失败")
        state.loading && state.snapshot == null -> Pair("电池 --%", "刷新中…")
        state.snapshot != null -> {
            val s = state.snapshot
            val currentA = BatteryFormat.currentANum(s.current)
            val charging = !currentA.isNaN() && currentA > 0
            if (charging) Pair("电池 ${s.volume}% 充电中", "${currentA}A · ${BatteryFormat.tempC(s.temp)}°C · 压差 ${s.diffMv}mV")
            else Pair("电池 ${s.volume}%", "${BatteryFormat.tempC(s.temp)}°C · 压差 ${s.diffMv}mV")
        }
        else -> Pair("电池 --%", "已启动")
    }

    private fun buildNotification(text: String, state: BatteryRepository.UiState? = null): Notification {
        val (title, body) = if (state != null) describe(state) else Pair("电池监控", text)
        val pct = state?.snapshot?.volume
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingMainIntent())
        pct?.let {
            builder.setLargeIcon(batteryBitmap(it))
            builder.setProgress(100, it, false)
        }
        return builder.build()
    }

    private fun pendingMainIntent(): android.app.PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        return android.app.PendingIntent.getActivity(
            this, 0, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 大图标：圆角深色底 + 大号电量数字。 */
    private fun batteryBitmap(pct: Int): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#12161F") }
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 20f, 20f, bg)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (pct < 20) Color.parseColor("#F0726D")
            else if (pct <= 30) Color.parseColor("#F0B04D")
            else Color.parseColor("#35D9B8")
            textSize = 34f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawText("$pct%", size / 2f, size / 2f + 12f, text)
        return bmp
    }

    companion object {
        private const val CHANNEL_ID = "battery_monitor"
        private const val NOTIF_ID = 1001

        private val _running = kotlinx.coroutines.flow.MutableStateFlow(false)
        val running: kotlinx.coroutines.flow.StateFlow<Boolean> = _running

        fun start(context: Context) {
            context.startForegroundService(Intent(context, BatteryMonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BatteryMonitorService::class.java))
        }
    }
}
