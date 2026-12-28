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
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import java.util.Locale

/**
 * 桌面小组件：智霸锂电电量（深色圆角卡：大号电量 + 状态/功率/电流 + 温度/压差/电压一行 + 右上角手动刷新）。
 * 数据流：BatteryRepository 每次刷新终态 → BatteryWidget.push；系统周期回调(onUpdate)兜底拉新；
 * 右上角刷新按钮发广播触发即时刷新。最近一次成功快照持久化到 SharedPreferences，进程冷启动也能显示。
 * 尺寸适配：按格宽分两档布局（≥3 列用大字号版），拉伸后内容同步放大（onAppWidgetOptionsChanged 重推）。
 */
class BatteryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        AppStore.init(context)
        BatteryWidget.push(context, BatteryRepository.state.value)
        // 有登录+编号时主动拉一次新数据(完成后仓库会再推送刷新小组件)
        if (AppStore.token.isNotEmpty() && AppStore.batterySn.isNotEmpty()) BatteryRepository.refresh()
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        AppStore.init(context)
        // 拉伸/缩放时按新尺寸重选布局并重推，内容跟随变大变小
        BatteryWidget.push(context, BatteryRepository.state.value)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            AppStore.init(context)
            // 手动刷新：仓库刷新完成(成功/失败/失效)会自动推送小组件
            BatteryRepository.refresh()
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_REFRESH = "com.wenzhan.toolbox.widget.ACTION_BATTERY_REFRESH"
    }
}

object BatteryWidget {

    private const val COL_TEXT = 0xFFEEF2F7.toInt()
    private const val COL_MUTED = 0xFF8B94A6.toInt()
    private const val COL_ACCENT = 0xFF35D9B8.toInt()
    private const val COL_WARN = 0xFFF0B04D.toInt()
    private const val COL_BAD = 0xFFF0726D.toInt()

    private const val PREFS_NAME = "wenzhan_widget"
    private const val K_SOC = "smart_soc"
    private const val K_TEMP = "smart_temp"
    private const val K_DIFF = "smart_diff"
    private const val K_VOLTAGE = "smart_voltage"
    private const val K_CHARGING = "smart_charging"
    private const val K_POWER = "smart_power"
    private const val K_CURRENT = "smart_current"

    /** 组件展示所需的扁平字段（与 RemoteViews 一一对应，便于持久化/恢复）。 */
    private data class SmartData(
        val soc: Int,
        val tempC: Int?,
        val diffMv: Int,
        val voltage: String,
        val charging: Boolean,
        val power: String,
        val current: String,
    )

    /** 宽度分档：≥200dp(约 3 列起)用大字号布局，否则紧凑版。 */
    private fun layoutFor(mgr: AppWidgetManager, appWidgetId: Int): Int {
        val widthDp = mgr.getAppWidgetOptions(appWidgetId)
            .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        return if (widthDp >= 200) R.layout.widget_battery_large else R.layout.widget_battery
    }

    private fun formatCurrent(a: Double): String = when {
        a.isNaN() -> "--"
        a == a.toInt().toDouble() -> a.toInt().toString()
        else -> String.format(Locale.US, "%.1f", a)
    }

    private fun toSmartData(snap: BatteryRepository.Snapshot): SmartData {
        val a = BatteryFormat.currentANum(snap.current)
        return SmartData(
            soc = snap.volume,
            tempC = BatteryFormat.tempC(snap.temp).toIntOrNull(),
            diffMv = snap.diffMv,
            voltage = BatteryFormat.voltageV(snap.voltage),
            charging = !a.isNaN() && a > 0,
            power = BatteryFormat.chargeWatt(snap.current, snap.voltage),
            current = formatCurrent(a),
        )
    }

    private fun saveCache(ctx: Context, data: SmartData) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt(K_SOC, data.soc)
            .putInt(K_TEMP, data.tempC ?: Int.MIN_VALUE)
            .putInt(K_DIFF, data.diffMv)
            .putString(K_VOLTAGE, data.voltage)
            .putBoolean(K_CHARGING, data.charging)
            .putString(K_POWER, data.power)
            .putString(K_CURRENT, data.current)
            .apply()
    }

    private fun loadCache(ctx: Context): SmartData? {
        val sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!sp.contains(K_SOC)) return null
        val soc = sp.getInt(K_SOC, -1)
        if (soc !in 0..100) return null
        val tempRaw = sp.getInt(K_TEMP, Int.MIN_VALUE)
        return SmartData(
            soc = soc,
            tempC = if (tempRaw == Int.MIN_VALUE) null else tempRaw,
            diffMv = sp.getInt(K_DIFF, 0),
            voltage = sp.getString(K_VOLTAGE, "--") ?: "--",
            charging = sp.getBoolean(K_CHARGING, false),
            power = sp.getString(K_POWER, "--") ?: "--",
            current = sp.getString(K_CURRENT, "--") ?: "--",
        )
    }

    /** 把最新状态渲染到桌面全部小组件实例；逐实例按自身尺寸选布局；任意线程可调。 */
    fun push(context: Context?, state: BatteryRepository.UiState) {
        val ctx = context ?: return
        val live = state.snapshot?.let { toSmartData(it) }
        if (live != null) saveCache(ctx, live)
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, BatteryWidgetProvider::class.java))
        for (id in ids) {
            val display: SmartData? = when {
                state.expired -> null
                live != null -> live
                state.error != null -> null
                else -> loadCache(ctx)
            }
            mgr.updateAppWidget(id, buildViews(ctx, state, display, layoutFor(mgr, id)))
        }
    }

    /** 组装RemoteViews(布局由尺寸决定,两版 id 一致)。 */
    private fun buildViews(
        ctx: Context,
        state: BatteryRepository.UiState,
        data: SmartData?,
        layout: Int,
    ): RemoteViews {
        val rv = RemoteViews(ctx.packageName, layout)
        when {
            state.expired -> renderNoData(
                rv,
                socColor = COL_BAD,
                stateText = "登录已失效",
                stateColor = COL_BAD,
                subText = "打开 APP 重新登录",
                subColor = COL_MUTED,
            )
            data != null -> renderData(rv, data)
            state.error != null -> renderNoData(
                rv,
                socColor = COL_BAD,
                stateText = "刷新失败",
                stateColor = COL_BAD,
                subText = "刷新失败 · 打开 APP 查看",
                subColor = COL_TEXT,
            )
            else -> renderNoData(
                rv,
                socColor = COL_MUTED,
                stateText = null,
                stateColor = COL_MUTED,
                subText = "智霸锂电 · 打开 APP 刷新",
                subColor = COL_MUTED,
            )
        }
        // 整卡点击进 APP;右上角刷新按钮独立广播
        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(ctx))
        rv.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(ctx))
        return rv
    }

    private fun renderData(rv: RemoteViews, d: SmartData) {
        val socColor = when {
            d.soc < 20 -> COL_BAD
            d.soc <= 30 -> COL_WARN
            else -> COL_ACCENT
        }
        rv.setTextViewText(R.id.widget_soc, d.soc.toString())
        rv.setTextViewText(R.id.widget_soc_unit, "%")
        rv.setTextColor(R.id.widget_soc, socColor)
        rv.setTextColor(R.id.widget_soc_unit, socColor)

        // 常显一行：温度 / 压差 / 电压，按阈值分色
        val temp = d.tempC
        val tempColor = when {
            temp == null -> COL_TEXT
            temp >= 60 -> COL_BAD
            temp >= 45 -> COL_WARN
            else -> COL_TEXT
        }
        rv.setTextViewText(R.id.widget_temp, if (temp == null) "--°C" else "${temp}°C")
        rv.setTextColor(R.id.widget_temp, tempColor)

        rv.setTextViewText(R.id.widget_diff, "压差 ${d.diffMv}mV")
        rv.setTextColor(
            R.id.widget_diff,
            when {
                d.diffMv >= 100 -> COL_BAD
                d.diffMv >= 20 -> COL_WARN
                else -> COL_TEXT
            },
        )

        rv.setTextViewText(R.id.widget_voltage, "${d.voltage}V")
        rv.setTextColor(R.id.widget_voltage, COL_TEXT)
        rv.setViewVisibility(R.id.widget_metrics, View.VISIBLE)
        rv.setViewVisibility(R.id.widget_sub, View.GONE)

        // 右侧中心：充电中 + 功率 + 电流；静置只显示「静置中」
        rv.setViewVisibility(R.id.widget_state, View.VISIBLE)
        if (d.charging) {
            rv.setTextViewText(R.id.widget_state, "充电中")
            rv.setTextColor(R.id.widget_state, COL_ACCENT)
            rv.setTextViewText(R.id.widget_power, if (d.power == "--") "--" else "${d.power} W")
            rv.setTextColor(R.id.widget_power, COL_TEXT)
            rv.setViewVisibility(R.id.widget_power, View.VISIBLE)
            rv.setTextViewText(R.id.widget_current, if (d.current == "--") "--" else "${d.current} A")
            rv.setTextColor(R.id.widget_current, COL_MUTED)
            rv.setViewVisibility(R.id.widget_current, View.VISIBLE)
        } else {
            rv.setTextViewText(R.id.widget_state, "静置中")
            rv.setTextColor(R.id.widget_state, COL_MUTED)
            rv.setViewVisibility(R.id.widget_power, View.GONE)
            rv.setViewVisibility(R.id.widget_current, View.GONE)
        }
    }

    private fun renderNoData(
        rv: RemoteViews,
        socColor: Int,
        stateText: String?,
        stateColor: Int,
        subText: String,
        subColor: Int,
    ) {
        rv.setTextViewText(R.id.widget_soc, "--")
        rv.setTextViewText(R.id.widget_soc_unit, "%")
        rv.setTextColor(R.id.widget_soc, socColor)
        rv.setTextColor(R.id.widget_soc_unit, socColor)
        rv.setViewVisibility(R.id.widget_metrics, View.GONE)
        if (stateText != null) {
            rv.setTextViewText(R.id.widget_state, stateText)
            rv.setTextColor(R.id.widget_state, stateColor)
            rv.setViewVisibility(R.id.widget_state, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.widget_state, View.GONE)
        }
        rv.setViewVisibility(R.id.widget_power, View.GONE)
        rv.setViewVisibility(R.id.widget_current, View.GONE)
        rv.setTextViewText(R.id.widget_sub, subText)
        rv.setTextColor(R.id.widget_sub, subColor)
        rv.setViewVisibility(R.id.widget_sub, View.VISIBLE)
    }

    private fun openAppIntent(ctx: Context): PendingIntent {
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        return PendingIntent.getActivity(
            ctx, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun refreshIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 1,
            Intent(ctx, BatteryWidgetProvider::class.java).setAction(BatteryWidgetProvider.ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
