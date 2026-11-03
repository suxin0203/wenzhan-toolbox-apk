package com.wenzhan.toolbox.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore

/**
 * 桌面小组件：智霸锂电电量（深色圆角卡：大号电量 + 一行状态 + 右上角手动刷新）。
 * 数据流：BatteryRepository 每次刷新终态 → BatteryWidget.push；系统周期回调(onUpdate)兜底拉新；
 * 右上角刷新按钮发广播触发即时刷新。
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

    private val SOC_COLOR_OK = 0xFF35D9B8.toInt()
    private val SOC_COLOR_MID = 0xFFF0B04D.toInt()
    private val SOC_COLOR_LOW = 0xFFF0726D.toInt()

    /** 宽度分档：≥200dp(约 3 列起)用大字号布局，否则紧凑版。 */
    private fun layoutFor(mgr: AppWidgetManager, appWidgetId: Int): Int {
        val widthDp = mgr.getAppWidgetOptions(appWidgetId)
            .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        return if (widthDp >= 200) R.layout.widget_battery_large else R.layout.widget_battery
    }

    /** 把最新状态渲染到桌面全部小组件实例；逐实例按自身尺寸选布局；任意线程可调。 */
    fun push(context: Context?, state: BatteryRepository.UiState) {
        val ctx = context ?: return
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, BatteryWidgetProvider::class.java))
        for (id in ids) {
            mgr.updateAppWidget(id, buildViews(ctx, state, layoutFor(mgr, id)))
        }
    }

    /** 组装RemoteViews(布局由尺寸决定,两版 id 一致)。 */
    private fun buildViews(ctx: Context, state: BatteryRepository.UiState, layout: Int): RemoteViews {
        val rv = RemoteViews(ctx.packageName, layout)
        val snap = state.snapshot
        when {
            state.expired -> {
                rv.setTextViewText(R.id.widget_soc, "--%")
                rv.setTextColor(R.id.widget_soc, SOC_COLOR_LOW)
                rv.setTextViewText(R.id.widget_sub, "登录已失效")
            }
            snap != null -> {
                val pct = snap.volume
                rv.setTextViewText(R.id.widget_soc, "$pct%")
                rv.setTextColor(
                    R.id.widget_soc,
                    when {
                        pct < 20 -> SOC_COLOR_LOW
                        pct <= 30 -> SOC_COLOR_MID
                        else -> SOC_COLOR_OK
                    },
                )
                val a = BatteryFormat.currentANum(snap.current)
                val charging = !a.isNaN() && a > 0
                rv.setTextViewText(
                    R.id.widget_sub,
                    if (charging) "充电中 · ${BatteryFormat.tempC(snap.temp)}°C · 压差 ${snap.diffMv}mV"
                    else "${BatteryFormat.tempC(snap.temp)}°C · 压差 ${snap.diffMv}mV",
                )
            }
            state.error != null -> {
                rv.setTextViewText(R.id.widget_soc, "--%")
                rv.setTextColor(R.id.widget_soc, SOC_COLOR_LOW)
                rv.setTextViewText(R.id.widget_sub, "刷新失败 · 打开 APP 查看")
            }
            else -> {
                rv.setTextViewText(R.id.widget_soc, "--%")
                rv.setTextColor(R.id.widget_soc, SOC_COLOR_OK)
                rv.setTextViewText(R.id.widget_sub, "智霸锂电 · 打开 APP 刷新")
            }
        }
        // 整卡点击进 APP;右上角刷新按钮独立广播
        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(ctx))
        rv.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(ctx))
        return rv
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
