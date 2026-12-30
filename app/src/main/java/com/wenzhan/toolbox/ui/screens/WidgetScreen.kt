package com.wenzhan.toolbox.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.widget.BatteryBleWidgetProvider
import com.wenzhan.toolbox.widget.BatteryWidgetProvider

// 组件固定深色底，不随 App 主题变化（与 widget/ 下 RemoteViews 的颜色保持一致）
private val WgBg = Color(0xFF12161F)
private val WgTxt = Color(0xFFEEF2F7)
private val WgMut = Color(0xFF8B94A6)
private val WgAcc = Color(0xFF35D9B8)
private val WgBad = Color(0xFFF0726D)
private val WgWarn = Color(0xFFF0B04D)
private val WgDim = Color(0xFF5C6575)

/**
 * 桌面小组件（原型 scr-widget）：两个 4×2 组件的状态预览与说明。
 * 真正的小组件由 widget/ 下的 RemoteViews 提供，这里按同一套「全部居中」设计做固定深色预览。
 */
@Composable
fun WidgetScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var smartState by remember { mutableIntStateOf(0) } // 0 充电中 1 静置 2 刷新失败 3 初始
    var bleState by remember { mutableIntStateOf(0) }   // 0 正常 1 无数据

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "桌面小组件", subtitle = "4×2 · 固定深色底 · 不随主题", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            WzSecTitle("智霸组件 · 智霸锂电电量", trailing = "4×2")
            Spacer(Modifier.height(8.dp))
            WzSegs(
                items = listOf("充电中", "静置", "刷新失败", "初始"), selected = smartState,
                onSelect = { smartState = it }, modifier = Modifier.fillMaxWidth(), small = true,
            )
            Spacer(Modifier.height(10.dp))
            // 预览台
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF141C26)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (smartState) {
                    0 -> {
                        WgSmart(soc = "79", color = WgAcc, charge = "充电中 · 336W · 4.2A", metrics = WgMetrics(28, WgAcc, 12, WgWarn, "80"))
                        WgSmart(soc = "79", color = WgAcc, charge = "充电中 · 336W · 4.2A", metrics = WgMetrics(28, WgAcc, 12, WgWarn, "80"), compact = true)
                        Text("宽版 / 紧凑版", fontSize = 11.5.sp, color = Color(0xFF475467))
                    }
                    1 -> WgSmart(soc = "79", color = WgAcc, metrics = WgMetrics(28, WgAcc, 12, WgWarn, "80"))
                    2 -> WgSmart(soc = "--", color = WgBad, sub = "刷新失败 · 打开 APP 查看")
                    else -> WgSmart(soc = "--", color = WgMut, sub = "打开 APP 刷新")
                }
            }
            Spacer(Modifier.height(10.dp))
            WzBtn(
                "添加到桌面",
                onClick = { pinWidgetToHome(context, BatteryWidgetProvider::class.java) },
                block = true, kind = WzBtnKind.Line,
            )

            Spacer(Modifier.height(14.dp))
            WzSecTitle("蓝牙组件 · 智霸蓝牙电量", trailing = "4×2")
            Spacer(Modifier.height(8.dp))
            WzSegs(
                items = listOf("正常", "无数据"), selected = bleState,
                onSelect = { bleState = it }, modifier = Modifier.fillMaxWidth(), small = true,
            )
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF141C26)).padding(16.dp),
            ) {
                if (bleState == 0) {
                    WgBle(soc = "62", color = WgAcc, sub = "HBB **** 7K2 · 扫描于 12:04")
                } else {
                    WgBle(soc = "--", color = WgMut, sub = "点右上角扫描")
                }
            }
            Spacer(Modifier.height(10.dp))
            WzBtn(
                "添加到桌面",
                onClick = { pinWidgetToHome(context, BatteryBleWidgetProvider::class.java) },
                block = true, kind = WzBtnKind.Line,
            )

            Spacer(Modifier.height(14.dp))
            WzCard(flat = true, tight = true) {
                Text("点击打开 App · 右上角刷新 · 固定深色底", fontSize = 11.5.sp, lineHeight = 18.sp, color = Mut)
                Text("添加方式：点上方「添加到桌面」，或长按桌面 → 小组件", fontSize = 11.5.sp, lineHeight = 18.sp, color = Mut, modifier = Modifier.padding(top = 6.dp))
                Text("蓝牙组件自动刷新间隔在「电池 → 蓝牙电池 → 高级与诊断」里设置。", fontSize = 11.5.sp, lineHeight = 18.sp, color = WgAcc, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** 组件底部常显指标：温度 / 压差 / 电压（阈值色） */
private data class WgMetrics(val temp: Int, val tempColor: Color, val diff: Int, val diffColor: Color, val voltage: String)

/** 智霸锂电组件预览：全部居中，百分比为主体 */
@Composable
private fun WgSmart(
    soc: String,
    color: Color,
    charge: String? = null,
    metrics: WgMetrics? = null,
    sub: String? = null,
    compact: Boolean = false,
) {
    val m = if (compact) Modifier.widthIn(max = 250.dp) else Modifier
    Column(
        m.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WgBg).padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 10.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(if (compact) 30.dp else 36.dp)) {
            if (charge != null) {
                // 充电中：顶部显示 5A / 10A / 20A 档位（与实际小组件一致，选中 10A 示例）
                Row(
                    Modifier.fillMaxWidth().padding(end = if (compact) 36.dp else 42.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("5A", "10A", "20A").forEachIndexed { i, label ->
                        val sel = i == 1
                        Box(
                            Modifier.weight(1f).height(if (compact) 22.dp else 26.dp).clip(CircleShape)
                                .background(if (sel) WgAcc else Color(0x1FFFFFFF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label, fontSize = if (compact) 9.5.sp else 11.sp, fontWeight = FontWeight.Bold,
                                color = if (sel) Color(0xFF06231D) else WgTxt,
                            )
                        }
                    }
                }
            } else {
                Text("智霸锂电", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WgMut, modifier = Modifier.align(Alignment.Center))
            }
            Box(
                Modifier.size(if (compact) 30.dp else 36.dp).clip(CircleShape).background(Color(0x14FFFFFF)).align(Alignment.CenterEnd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Refresh, null, tint = WgAcc, modifier = Modifier.size(if (compact) 18.dp else 20.dp))
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                soc, fontSize = if (compact) 34.sp else 44.sp, lineHeight = if (compact) 36.sp else 46.sp,
                fontFamily = Mono, fontWeight = FontWeight.Bold, color = color,
            )
            if (soc != "--") {
                Text("%", fontSize = if (compact) 13.sp else 16.sp, fontWeight = FontWeight.Bold, color = color.copy(alpha = 0.75f), modifier = Modifier.padding(start = 1.dp, bottom = 3.dp))
            }
        }
        if (charge != null) {
            Text(charge, fontSize = if (compact) 10.sp else 11.sp, fontWeight = FontWeight.Bold, color = WgAcc, modifier = Modifier.padding(top = 1.dp))
        }
        if (sub != null) {
            Text(sub, fontSize = if (compact) 10.sp else 11.sp, fontWeight = FontWeight.Bold, color = WgMut, modifier = Modifier.padding(top = 2.dp))
        }
        if (metrics != null) {
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.Bottom) {
                Text("${metrics.temp}°C", fontSize = if (compact) 9.5.sp else 10.5.sp, fontWeight = FontWeight.Bold, color = metrics.tempColor)
                Text(" · ", fontSize = if (compact) 9.5.sp else 10.5.sp, color = WgDim)
                Text("压差 ${metrics.diff}mV", fontSize = if (compact) 9.5.sp else 10.5.sp, fontWeight = FontWeight.Bold, color = metrics.diffColor)
                Text(" · ", fontSize = if (compact) 9.5.sp else 10.5.sp, color = WgDim)
                Text("${metrics.voltage}V", fontSize = if (compact) 9.5.sp else 10.5.sp, fontWeight = FontWeight.Bold, color = WgTxt)
            }
        }
    }
}

/** 智霸蓝牙电量组件预览：全部居中 */
@Composable
private fun WgBle(soc: String, color: Color, sub: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WgBg).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(36.dp)) {
            Text("智霸蓝牙电量", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WgMut, modifier = Modifier.align(Alignment.Center))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color(0x14FFFFFF)).align(Alignment.CenterEnd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Refresh, null, tint = WgAcc, modifier = Modifier.size(20.dp))
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(soc, fontSize = 46.sp, lineHeight = 48.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = color)
            if (soc != "--") {
                Text("%", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color.copy(alpha = 0.75f), modifier = Modifier.padding(start = 1.dp, bottom = 3.dp))
            }
        }
        Text(sub, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (soc == "--") WgMut else WgTxt, modifier = Modifier.padding(top = 2.dp))
    }
}

/** 应用内一键把小组件 pin 到桌面（系统弹确认框；桌面不支持时给出手动添加提示）。 */
private fun pinWidgetToHome(context: Context, provider: Class<*>) {
    val mgr = AppWidgetManager.getInstance(context)
    val comp = ComponentName(context, provider)
    val supported = runCatching { mgr.isRequestPinAppWidgetSupported }.getOrDefault(false)
    if (!supported) {
        Toast.makeText(context, "当前桌面不支持一键添加，请长按桌面 → 小组件", Toast.LENGTH_SHORT).show()
        return
    }
    val ok = runCatching { mgr.requestPinAppWidget(comp, null, null) }.getOrDefault(false)
    Toast.makeText(
        context,
        if (ok) "请在桌面确认添加" else "添加失败，请长按桌面 → 小组件",
        Toast.LENGTH_SHORT,
    ).show()
}
