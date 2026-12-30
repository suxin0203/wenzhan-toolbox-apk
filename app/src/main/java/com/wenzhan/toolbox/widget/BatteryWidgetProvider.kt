package com.wenzhan.toolbox.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.runBlocking
import java.util.Locale

/**
 * 桌面小组件：智霸锂电电量（深色圆角卡：全部居中，大号电量为主体；充电时下方追加「充电中 · 功率 · 电流」；底部常显温度/压差/电压；右上角手动刷新）。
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
        // 顺便同步一次当前充电限流档位（用于充电时高亮 5A/10A/20A）
        BatteryWidget.syncChargeLimit(context, goAsync())
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        AppStore.init(context)
        // 拉伸/缩放时按新尺寸重算字号重推，百分比随组件一起变大变小
        BatteryWidget.push(context, BatteryRepository.state.value)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> {
                AppStore.init(context)
                // 手动刷新：仓库刷新完成(成功/失败/失效)会自动推送小组件
                BatteryRepository.refresh()
                BatteryWidget.syncChargeLimit(context, goAsync())
                return
            }
            ACTION_SET_CURRENT -> {
                AppStore.init(context)
                val amp = intent.getIntExtra(EXTRA_CURRENT, 0)
                if (amp == 5 || amp == 10 || amp == 20) {
                    BatteryWidget.setChargeCurrent(context, amp, goAsync())
                }
                return
            }
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_REFRESH = "com.wenzhan.toolbox.widget.ACTION_BATTERY_REFRESH"
        const val ACTION_SET_CURRENT = "com.wenzhan.toolbox.widget.ACTION_SET_CURRENT"
        const val EXTRA_CURRENT = "current"
    }
}

object BatteryWidget {

    private const val COL_TEXT = 0xFFEEF2F7.toInt()
    private const val COL_MUTED = 0xFF8B94A6.toInt()
    private const val COL_ACCENT = 0xFF35D9B8.toInt()
    private const val COL_WARN = 0xFFF0B04D.toInt()
    private const val COL_BAD = 0xFFF0726D.toInt()
    private const val COL_COLD = 0xFF5AB0FF.toInt()

    private const val PREFS_NAME = "wenzhan_widget"
    private const val K_SOC = "smart_soc"
    private const val K_TEMP = "smart_temp"
    private const val K_DIFF = "smart_diff"
    private const val K_VOLTAGE = "smart_voltage"
    private const val K_CHARGING = "smart_charging"
    private const val K_POWER = "smart_power"
    private const val K_CURRENT = "smart_current"
    private const val K_LIMIT = "smart_limit"
    private const val K_LIMIT_SN = "smart_limit_sn"

    /** 充电时可点的三档限流（安培 -> 按钮 id） */
    private val GEARS = listOf(
        5 to R.id.widget_gear5,
        10 to R.id.widget_gear10,
        20 to R.id.widget_gear20,
    )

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

    /** 组件当前尺寸（dp）。竖屏读 MIN_*，横屏读 MAX_*；拿不到时按 4×2 默认 250×110。 */
    internal data class Dims(val widthDp: Int, val heightDp: Int, val large: Boolean)

    internal fun dimsFor(ctx: Context, mgr: AppWidgetManager, id: Int): Dims {
        val o = mgr.getAppWidgetOptions(id)
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val width = if (w > 0) w else 250
        val height = if (h > 0) h else 110
        return Dims(width, height, width >= 200)
    }

    /** 自适应字号（dp，不受系统字体缩放影响）：百分比尽量占满可用宽高，其余文案按 min(宽/250, 高/110) 等比放大。 */
    internal data class SmartSizes(val socDp: Float, val unitDp: Float, val chargeDp: Float, val metricsDp: Float, val subDp: Float, val gearDp: Float)

    internal fun smartSizes(
        widthDp: Int,
        heightDp: Int,
        large: Boolean,
        charging: Boolean,
        metricsShown: Boolean,
        subShown: Boolean,
    ): SmartSizes {
        val padH = if (large) 14f else 10f
        val padTop = if (large) 5f else 4f
        val padBottom = if (large) 9f else 7f
        val titleH = if (large) 36f else 30f
        val k = minOf(widthDp / 250f, heightDp / 110f).coerceIn(0.85f, 2.4f)
        val small = 10.5f * k
        val gear = ((if (large) 11f else 9.5f) * k).coerceIn(8.5f, 15f)
        val fixedV = titleH + padTop + padBottom +
            (if (charging) small * 1.25f + 1f else 0f) +
            (if (metricsShown) small * 1.25f + 1f else 0f) +
            (if (subShown) small * 1.25f + 2f else 0f)
        val byHeight = (heightDp - fixedV) / 1.16f
        val byWidth = (widthDp - padH * 2 - 8f) / 2.05f
        val soc = minOf(byHeight, byWidth, 150f).coerceAtLeast(22f)
        return SmartSizes(soc, soc * 0.32f, small, small, small, gear)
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

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 读上次已知的充电限流档位（仅当属于当前电池编号时有效）。 */
    private fun loadLimit(ctx: Context): Int? = runCatching {
        val p = prefs(ctx)
        val sn = p.getString(K_LIMIT_SN, "") ?: ""
        if (sn.isEmpty() || sn != AppStore.batterySn.uppercase()) return@runCatching null
        p.getInt(K_LIMIT, 0).takeIf { it == 5 || it == 10 || it == 20 }
    }.getOrNull()

    private fun saveLimit(ctx: Context, amp: Int) {
        runCatching {
            prefs(ctx).edit().putString(K_LIMIT_SN, AppStore.batterySn.uppercase()).putInt(K_LIMIT, amp).apply()
        }
    }

    /** 后台同步当前充电限流档位（用于充电时高亮对应档位）；完成后重推组件。 */
    fun syncChargeLimit(ctx: Context, pending: BroadcastReceiver.PendingResult) {
        Thread {
            try {
                if (AppStore.token.isNotEmpty() && AppStore.batterySn.isNotEmpty()) {
                    val (cur, _) = runBlocking { BatteryRepository.chargeCurrent() }
                    if (cur != null) {
                        saveLimit(ctx, cur)
                        push(ctx, BatteryRepository.state.value)
                    }
                }
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }.start()
    }

    /** 小组件上点 5A / 10A / 20A：直接调用云端限流接口，Toast 反馈并刷新高亮。 */
    fun setChargeCurrent(ctx: Context, amp: Int, pending: BroadcastReceiver.PendingResult) {
        Thread {
            var msg: String? = null
            try {
                val r = runBlocking { BatteryRepository.chargeCurrentSet(amp, 20) }
                if (r.ok) {
                    saveLimit(ctx, amp)
                    push(ctx, BatteryRepository.state.value)
                    msg = "已设置 ${amp}A"
                } else {
                    msg = r.message.ifBlank { "设置失败" }
                }
            } catch (t: Throwable) {
                msg = t.message ?: "设置失败"
            } finally {
                val m = msg
                if (m != null) Handler(Looper.getMainLooper()).post {
                    Toast.makeText(ctx.applicationContext, m, Toast.LENGTH_SHORT).show()
                }
                pending.finish()
            }
        }.start()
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
            mgr.updateAppWidget(id, buildViews(ctx, state, display, dimsFor(ctx, mgr, id)))
        }
    }

    /** 组装RemoteViews：布局由宽度分档，字号由当前宽高实时计算（拉伸后立即变大变小）。 */
    private fun buildViews(
        ctx: Context,
        state: BatteryRepository.UiState,
        data: SmartData?,
        dims: Dims,
    ): RemoteViews {
        val layout = if (dims.large) R.layout.widget_battery_large else R.layout.widget_battery
        val rv = RemoteViews(ctx.packageName, layout)
        val sizes: SmartSizes
        val limit = loadLimit(ctx)
        if (data != null) {
            renderData(rv, data, limit)
            sizes = smartSizes(dims.widthDp, dims.heightDp, dims.large, charging = data.charging, metricsShown = true, subShown = false)
        } else {
            when {
                state.expired -> renderNoData(rv, COL_BAD, "登录已失效 · 打开 APP 重新登录", COL_BAD)
                state.error != null -> renderNoData(rv, COL_BAD, "刷新失败 · 打开 APP 查看", COL_BAD)
                else -> renderNoData(rv, COL_MUTED, "打开 APP 刷新", COL_MUTED)
            }
            sizes = smartSizes(dims.widthDp, dims.heightDp, dims.large, charging = false, metricsShown = false, subShown = true)
        }
        applySmartSizes(rv, sizes)
        // 整卡点击进 APP;右上角刷新按钮独立广播
        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(ctx))
        rv.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(ctx))
        GEARS.forEach { (amp, id) -> rv.setOnClickPendingIntent(id, gearIntent(ctx, amp)) }
        return rv
    }

    private fun applySmartSizes(rv: RemoteViews, s: SmartSizes) {
        fun dp(id: Int, v: Float) = rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, v)
        dp(R.id.widget_soc, s.socDp)
        dp(R.id.widget_soc_unit, s.unitDp)
        dp(R.id.widget_charge, s.chargeDp)
        dp(R.id.widget_sub, s.subDp)
        dp(R.id.widget_temp, s.metricsDp)
        dp(R.id.widget_diff, s.metricsDp)
        dp(R.id.widget_voltage, s.metricsDp)
        dp(R.id.widget_dot1, s.metricsDp)
        dp(R.id.widget_dot2, s.metricsDp)
        dp(R.id.widget_gear5, s.gearDp)
        dp(R.id.widget_gear10, s.gearDp)
        dp(R.id.widget_gear20, s.gearDp)
    }

    private fun renderData(rv: RemoteViews, d: SmartData, limit: Int?) {
        val socColor = when {
            d.soc < 20 -> COL_BAD
            d.soc <= 30 -> COL_WARN
            else -> COL_ACCENT
        }
        rv.setTextViewText(R.id.widget_soc, d.soc.toString())
        rv.setTextViewText(R.id.widget_soc_unit, "%")
        rv.setViewVisibility(R.id.widget_soc_unit, View.VISIBLE)
        rv.setTextColor(R.id.widget_soc, socColor)
        rv.setTextColor(R.id.widget_soc_unit, socColor)

        // 常显一行：温度 / 压差 / 电压（同字号同基线），温度按统一分级上色
        val temp = d.tempC
        val tempColor = when (BatteryFormat.tempLevel(temp?.toDouble())) {
            BatteryFormat.TempLevel.COLD -> COL_COLD
            BatteryFormat.TempLevel.OK -> COL_ACCENT
            BatteryFormat.TempLevel.WARN -> COL_WARN
            BatteryFormat.TempLevel.BAD -> COL_BAD
            BatteryFormat.TempLevel.UNKNOWN -> COL_TEXT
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

        // 静置不显示状态（默认就是静置）；仅充电时在百分比下方显示「充电中 · 功率 · 电流」
        if (d.charging) {
            val parts = ArrayList<String>(3)
            parts.add("充电中")
            if (d.power != "--") parts.add("${d.power}W")
            if (d.current != "--") parts.add("${d.current}A")
            rv.setTextViewText(R.id.widget_charge, parts.joinToString(" · "))
            rv.setTextColor(R.id.widget_charge, COL_ACCENT)
            rv.setViewVisibility(R.id.widget_charge, View.VISIBLE)
            // 充电时顶部标题换成 5A / 10A / 20A 档位按钮，可直调限流
            rv.setViewVisibility(R.id.widget_title, View.GONE)
            rv.setViewVisibility(R.id.widget_gears, View.VISIBLE)
            GEARS.forEach { (amp, id) ->
                val selected = limit == amp
                rv.setInt(id, "setBackgroundResource", if (selected) R.drawable.widget_gear_on else R.drawable.widget_gear_off)
                rv.setTextColor(id, if (selected) 0xFF06231D.toInt() else COL_TEXT)
            }
        } else {
            rv.setViewVisibility(R.id.widget_charge, View.GONE)
            rv.setViewVisibility(R.id.widget_gears, View.GONE)
            rv.setViewVisibility(R.id.widget_title, View.VISIBLE)
        }
    }

    private fun renderNoData(rv: RemoteViews, socColor: Int, subText: String, subColor: Int) {
        rv.setTextViewText(R.id.widget_soc, "--")
        rv.setTextColor(R.id.widget_soc, socColor)
        rv.setViewVisibility(R.id.widget_soc_unit, View.GONE)
        rv.setViewVisibility(R.id.widget_metrics, View.GONE)
        rv.setViewVisibility(R.id.widget_charge, View.GONE)
        rv.setViewVisibility(R.id.widget_gears, View.GONE)
        rv.setViewVisibility(R.id.widget_title, View.VISIBLE)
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

    private fun gearIntent(ctx: Context, amp: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 20 + amp,
            Intent(ctx, BatteryWidgetProvider::class.java)
                .setAction(BatteryWidgetProvider.ACTION_SET_CURRENT)
                .putExtra(BatteryWidgetProvider.EXTRA_CURRENT, amp),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
