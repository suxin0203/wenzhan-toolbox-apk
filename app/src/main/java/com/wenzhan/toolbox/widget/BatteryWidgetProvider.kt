package com.wenzhan.toolbox.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore

/**
 * 桌面小组件：智霸锂电电量（最简约：大号电量 + 一行状态）。
 * 数据流：BatteryRepository 每次刷新终态 → BatteryWidget.push；系统周期回调(onUpdate)兜底拉新。
 */
class BatteryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        AppStore.init(context)
        BatteryWidget.push(context, BatteryRepository.state.value)
        // 有登录+编号时主动拉一次新数据(完成后仓库会再推送刷新小组件)
        if (AppStore.token.isNotEmpty() && AppStore.batterySn.isNotEmpty()) BatteryRepository.refresh()
    }
}

object BatteryWidget {

    private val SOC_COLOR_OK = 0xFF35D9B8.toInt()
    private val SOC_COLOR_MID = 0xFFF0B04D.toInt()
    private val SOC_COLOR_LOW = 0xFFF0726D.toInt()

    /** 把最新状态渲染到桌面全部小组件实例；任意线程可调。 */
    fun push(context: Context?, state: BatteryRepository.UiState) {
        val ctx = context ?: return
        val rv = RemoteViews(ctx.packageName, R.layout.widget_battery)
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
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        rv.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                ctx, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        AppWidgetManager.getInstance(ctx).updateAppWidget(
            ComponentName(ctx, BatteryWidgetProvider::class.java),
            rv,
        )
    }
}
