package com.wenzhan.toolbox.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.core.blebattery.BatteryBleScanner
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * 桌面小组件：智霸蓝牙电量（蓝牙电显版）。
 * 数据流：广播名解析（编号+SOC），无需连接。刷新时做一次约 5 秒的短扫描，
 * 取已绑定列表里第一块扫到的电池最新广播；结果落盘，跨进程重启也能显示最近一次电量。
 * 刷新途径：右上角按钮（失败给原因）/ 系统周期 onUpdate 30 分钟兜底（失败静默保留旧值）/ 拉伸重排。
 */
class BatteryBleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        AppStore.init(context)
        BleWidget.push(context)
        // 周期兜底：静默短扫描一次（失败保留旧值不刷错误文案）
        val pending = goAsync()
        BleWidget.scanAndPush(context, showErrors = false, onDone = { pending.finish() })
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        AppStore.init(context)
        BleWidget.push(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SCAN) {
            AppStore.init(context)
            val pending = goAsync()
            BleWidget.scanAndPush(context, showErrors = true, onDone = { pending.finish() })
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_SCAN = "com.wenzhan.toolbox.widget.ACTION_BLE_SCAN"
    }
}

object BleWidget {

    private const val COL_TEXT = 0xFFEEF2F7.toInt()
    private const val COL_MUTED = 0xFF8B94A6.toInt()
    private const val COL_ACCENT = 0xFF35D9B8.toInt()
    private const val COL_WARN = 0xFFF0B04D.toInt()
    private const val COL_BAD = 0xFFF0726D.toInt()

    /** 最近一次扫描结果（内存缓存 + 落盘，跨进程可用）。 */
    private data class Last(
        val soc: Int?,
        val code: String?,
        val timeMs: Long,
    )

    @Volatile
    private var last: Last? = null

    private fun formatTime(timeMs: Long): String =
        SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(timeMs))

    private fun maskCode(code: String): String =
        if (code.length > 8) code.take(3) + "****" + code.takeLast(3) else code

    private fun loadBoundCodes(): List<String> = runCatching {
        val arr = org.json.JSONArray(AppStore.bleBatteryCodes)
        (0 until arr.length()).map { arr.getString(it).uppercase() }
    }.getOrDefault(emptyList())

    /** 宽度分档：≥200dp(约 3 列起)用大字号布局。 */
    private fun layoutFor(mgr: AppWidgetManager, appWidgetId: Int): Int {
        val widthDp = mgr.getAppWidgetOptions(appWidgetId)
            .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        return if (widthDp >= 200) R.layout.widget_ble_large else R.layout.widget_ble
    }

    fun push(context: Context?) {
        val ctx = context ?: return
        if (last == null) {
            // 进程冷启动：从落盘恢复最近一次结果
            val soc = AppStore.bleWidgetSoc
            val code = AppStore.bleWidgetCode
            if (soc in 0..100) last = Last(soc, code, AppStore.bleWidgetTime)
        }
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, BatteryBleWidgetProvider::class.java))
        for (id in ids) {
            mgr.updateAppWidget(id, buildViews(ctx, layoutFor(mgr, id)))
        }
    }

    /** 推一条临时状态文案（不影响落盘的 last）。 */
    private fun pushStatus(context: Context, sub: String, isError: Boolean) {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, BatteryBleWidgetProvider::class.java))
        for (id in ids) {
            val rv = RemoteViews(context.packageName, layoutFor(mgr, id))
            val color = if (isError) COL_BAD else COL_ACCENT
            rv.setTextViewText(R.id.ble_soc, "--")
            rv.setTextViewText(R.id.ble_soc_unit, "%")
            rv.setTextColor(R.id.ble_soc, color)
            rv.setTextColor(R.id.ble_soc_unit, color)
            rv.setViewVisibility(R.id.ble_badge, View.GONE)
            rv.setTextViewText(R.id.ble_sub, sub)
            rv.setTextColor(R.id.ble_sub, if (isError) COL_BAD else COL_TEXT)
            rv.setOnClickPendingIntent(R.id.ble_root, openAppIntent(context))
            rv.setOnClickPendingIntent(R.id.ble_refresh, scanIntent(context))
            mgr.updateAppWidget(id, rv)
        }
    }

    private fun buildViews(ctx: Context, layout: Int): RemoteViews {
        val rv = RemoteViews(ctx.packageName, layout)
        val l = last
        if (l != null && l.soc != null) {
            rv.setTextViewText(R.id.ble_soc, l.soc.toString())
            rv.setTextViewText(R.id.ble_soc_unit, "%")
            val socColor = when {
                l.soc < 20 -> COL_BAD
                l.soc <= 30 -> COL_WARN
                else -> COL_ACCENT
            }
            rv.setTextColor(R.id.ble_soc, socColor)
            rv.setTextColor(R.id.ble_soc_unit, socColor)
            rv.setViewVisibility(R.id.ble_badge, View.VISIBLE)
            val codePart = l.code?.takeIf { it.isNotBlank() }?.let { maskCode(it) + " · " } ?: ""
            rv.setTextViewText(R.id.ble_sub, "${codePart}扫描于 ${formatTime(l.timeMs)}")
            rv.setTextColor(R.id.ble_sub, COL_TEXT)
        } else {
            rv.setTextViewText(R.id.ble_soc, "--")
            rv.setTextViewText(R.id.ble_soc_unit, "%")
            rv.setTextColor(R.id.ble_soc, COL_MUTED)
            rv.setTextColor(R.id.ble_soc_unit, COL_MUTED)
            rv.setViewVisibility(R.id.ble_badge, View.GONE)
            rv.setTextViewText(R.id.ble_sub, "蓝牙电显 · 点右上角扫描")
            rv.setTextColor(R.id.ble_sub, COL_TEXT)
        }
        rv.setOnClickPendingIntent(R.id.ble_root, openAppIntent(ctx))
        rv.setOnClickPendingIntent(R.id.ble_refresh, scanIntent(ctx))
        return rv
    }

    /** 刷新：短扫描一次，取绑定列表第一块扫到的电池。showErrors=true(手动点按钮)失败给原因;false(周期/服务)失败静默保留旧值。
     *  windowMs=单轮扫描窗口;onDone=一轮结束回调(Receiver 用于 finish goAsync,服务用于排下一轮),任何出口都会回调。 */
    fun scanAndPush(context: Context, windowMs: Long = 5000L, showErrors: Boolean = true, onDone: (() -> Unit)? = null) {
        val ctx = context.applicationContext
        fun done() { onDone?.invoke() }
        val codes = loadBoundCodes()
        if (codes.isEmpty()) {
            if (showErrors) pushStatus(ctx, "未绑定电池 · 打开 APP 绑定", isError = false)
            done(); return
        }
        val scanner = BatteryBleScanner(ctx)
        when {
            !scanner.permissionsOk() -> {
                if (showErrors) pushStatus(ctx, "需要「附近的设备」权限 · 打开 APP 授权", isError = true)
                done()
            }
            !scanner.bluetoothOn() -> {
                if (showErrors) pushStatus(ctx, "蓝牙未开启", isError = true)
                done()
            }
            else -> {
                val err = scanner.start()
                if (err != null) {
                    if (showErrors) pushStatus(ctx, err, isError = true)
                    done(); return
                }
                thread {
                    val best = HashMap<String, BatteryBleScanner.RadioEvent>()
                    runCatching {
                        runBlocking {
                            withTimeoutOrNull(windowMs) {
                                scanner.events.collect { ev ->
                                    val c = ev.code?.uppercase() ?: return@collect
                                    val old = best[c]
                                    if (old == null || ev.rssi >= old.rssi) best[c] = ev
                                }
                            }
                        }
                    }
                    scanner.stop()
                    val target = codes.firstNotNullOfOrNull { c -> best[c] }
                    if (target?.soc != null) {
                        last = Last(target.soc, target.code, target.timeMs)
                        AppStore.bleWidgetSoc = target.soc
                        AppStore.bleWidgetCode = target.code ?: ""
                        AppStore.bleWidgetTime = target.timeMs
                        push(ctx)
                    } else if (showErrors) {
                        pushStatus(ctx, "未扫到绑定电池广播 · 稍后再试", isError = true)
                    }
                    done()
                }
            }
        }
    }

    private fun openAppIntent(ctx: Context): PendingIntent {
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        return PendingIntent.getActivity(
            ctx, 2, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun scanIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 3,
            Intent(ctx, BatteryBleWidgetProvider::class.java).setAction(BatteryBleWidgetProvider.ACTION_SCAN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
