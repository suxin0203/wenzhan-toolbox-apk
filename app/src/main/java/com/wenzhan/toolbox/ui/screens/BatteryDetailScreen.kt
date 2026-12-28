package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.components.InfoDot
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzChip
import com.wenzhan.toolbox.ui.components.WzDialog
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzIconBtn
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzRow
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.components.WzSwitch
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Surface2
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.WarnSoft
import com.wenzhan.toolbox.ui.theme.isDarkTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 电池详情（原型 scr-cells，只读数据）：全部参数 / 单体电压 / 逐串读数 / 上次定位。
 * 电池控制是独立一页（BatteryControlScreen），从首页「控制」进入。
 */
@Composable
fun BatteryDetailScreen(onBack: () -> Unit) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    val snap = state.snapshot

    val diff = snap?.diffMv ?: 0
    val diffTone = when {
        diff >= 100 -> WzTone.Bad
        diff >= 20 -> WzTone.Warn
        else -> WzTone.Acc
    }
    val cellCount = snap?.cells?.size ?: 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(
            title = "电池详情",
            subtitle = (if (cellCount > 0) "$cellCount 串" else "电芯数据") + (snap?.typeName?.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""),
            onBack = onBack,
            actions = { if (snap != null) WzPill("压差 ${diff}mV", tone = diffTone) },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp)) {
            if (snap == null) {
                WzCard(tight = true) {
                    Text("暂无数据 · 先在首页刷新", color = Mut, fontSize = 12.5.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                }
            } else {
                OverviewContent(snap)
            }
        }
    }
}

@Composable
private fun OverviewContent(snap: BatteryRepository.Snapshot) {
    val temp = BatteryFormat.tempC(snap.temp).toDoubleOrNull()
    val tempColor = when {
        temp == null -> Txt
        temp >= 60 -> Bad
        temp >= 45 -> Warn
        else -> Acc
    }
    // ===== 全部参数 =====
    WzCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("全部参数", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
            Text(
                if (snap.reportTime > 0) SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(snap.reportTime)) + " 上报" else freshnessLabel(snap.reportTime),
                fontSize = 11.5.sp, color = Dim,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell(Modifier.weight(1f), "电流", BatteryFormat.currentA(snap.current), "A")
            StatCell(Modifier.weight(1f), "电压", BatteryFormat.voltageV(snap.voltage), "V")
            StatCell(Modifier.weight(1f), "剩余容量", BatteryFormat.capacityAh(snap.capacity), "Ah")
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell(Modifier.weight(1f), "累计循环", snap.cycle, "次")
            StatCell(Modifier.weight(1f), "健康度", snap.soh, "%")
            StatCell(Modifier.weight(1f), "电芯温度", BatteryFormat.tempC(snap.temp), "°C", tempColor)
        }
    }
    Spacer(Modifier.height(10.dp))

    // ===== 单体电压 =====
    WzCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("单体电压", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
            Text("${snap.cells.size} 串", fontSize = 11.5.sp, color = Dim)
        }
        Spacer(Modifier.height(10.dp))
        if (snap.cells.isEmpty()) {
            Text("无单体数据", color = Mut, fontSize = 12.5.sp)
        } else {
            val min = snap.cells.min()
            val max = snap.cells.max()
            val range = (max - min).takeIf { it > 0 } ?: 1
            Row(
                Modifier.fillMaxWidth().height(92.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                snap.cells.forEach { v ->
                    val frac = 0.18f + 0.82f * ((v - min).toFloat() / range)
                    val low = v == min && max > min
                    Box(
                        Modifier.weight(1f).fillMaxHeight(frac)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 1.dp, bottomEnd = 1.dp))
                            .background(if (low) Warn else Acc.copy(alpha = 0.85f)),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(com.wenzhan.toolbox.ui.theme.Line2))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row {
                    Text("最低 ", fontSize = 11.5.sp, color = Mut)
                    Text(String.format(Locale.US, "%.3f", min / 1000.0) + "V", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Warn, fontFamily = Mono)
                }
                Row {
                    Text("最高 ", fontSize = 11.5.sp, color = Mut)
                    Text(String.format(Locale.US, "%.3f", max / 1000.0) + "V", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Acc, fontFamily = Mono)
                }
                Row {
                    Text("压差 ", fontSize = 11.5.sp, color = Mut)
                    Text("${snap.diffMv}mV", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono)
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    // ===== 逐串读数 =====
    if (snap.cells.isNotEmpty()) {
        val min = snap.cells.min()
        val max = snap.cells.max()
        WzCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("逐串读数", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
                Text("按串号从左到右", fontSize = 11.5.sp, color = Dim)
            }
            Spacer(Modifier.height(10.dp))
            snap.cells.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { v ->
                        val peak = v == max && max != min
                        val low = v == min && max != min
                        Box(
                            Modifier.weight(1f).height(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        peak -> AccSoft
                                        low -> WarnSoft
                                        else -> Surface2
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                String.format(Locale.US, "%.3f", v / 1000.0),
                                fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Mono,
                                color = when {
                                    peak -> Acc
                                    low -> Warn
                                    else -> Txt
                                },
                            )
                        }
                    }
                    // 补齐空位保持 4 列对齐
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    // ===== 上次定位 =====
    // 接口缺字段/返回 null 时会解析成 NaN 或 0.0，这类无效坐标不展示定位卡
    val locLng = snap.lng?.takeIf { it.isFinite() && it != 0.0 }
    val locLat = snap.lat?.takeIf { it.isFinite() && it != 0.0 }
    if (locLng != null) {
        val context = LocalContext.current
        var locCopied by remember { mutableStateOf(false) }
        LaunchedEffect(locCopied) {
            if (locCopied) { kotlinx.coroutines.delay(2000); locCopied = false }
        }
        val coordText = if (locLat != null) BatteryFormat.coordText(locLng, locLat)
            else String.format(Locale.US, "%.6f", locLng)
        WzCard(tight = true, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("上次定位", fontSize = 11.5.sp, color = Mut)
                    Text(coordText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono, modifier = Modifier.padding(top = 3.dp))
                }
                WzBtn(
                    if (locCopied) "✓ 已复制" else "复制",
                    onClick = {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("location", coordText))
                        locCopied = true
                    },
                    small = true, kind = WzBtnKind.Line,
                )
            }
        }
    }
}

@Composable
private fun StatCell(modifier: Modifier, label: String, value: String, unit: String = "", valueColor: Color = Txt) {
    Column(modifier) {
        Text(label, fontSize = 11.5.sp, color = Mut, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Row {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = valueColor, fontFamily = Mono, modifier = Modifier.alignByBaseline())
            if (unit.isNotEmpty()) {
                Text(unit, fontSize = 11.sp, color = valueColor.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp).alignByBaseline())
            }
        }
    }
}

private fun freshnessLabel(reportTime: Long): String {
    if (reportTime == 0L) return "上报时间未知"
    val ageMin = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - reportTime)
    return when {
        ageMin <= 5 -> "在线 · $ageMin 分钟前上报"
        ageMin <= 30 -> "$ageMin 分钟前上报"
        else -> "⚠ $ageMin 分钟未上报"
    }
}
