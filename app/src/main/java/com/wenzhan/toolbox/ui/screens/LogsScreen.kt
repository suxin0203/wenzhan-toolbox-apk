package com.wenzhan.toolbox.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.blebattery.BatteryBleLog
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzDivider
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt

/**
 * 三合一日志页（原型 scr-logs）：请求 / 蓝牙 / 小牛 三个分段，上限、落盘文件与导出内容随分段切换。
 */
@Composable
fun LogsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) } // 0 请求 / 1 蓝牙 / 2 小牛
    var refreshTick by remember { mutableIntStateOf(0) }

    val entries = remember(tab, refreshTick) {
        when (tab) {
            0 -> RequestLog.all().asReversed()
            1 -> BatteryBleLog.all().asReversed()
            else -> NiuBleLog.all().asReversed()
        }
    }
    val fileNames = listOf("wenzhan-request-logs.txt", "ble_battery_log.txt", "niu_ble_log.txt")
    val meta = listOf(
        "内存最近 500 条 · 导出为落盘全文（${fileNames[0]}）",
        "内存最近 4000 条 · 超 4MB 归档 .old（${fileNames[1]}）",
        "内存最近 1500 条 · 导出为落盘全文（${fileNames[2]}）",
    )

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.openOutputStream(u)?.use { os ->
                    val text = when (tab) {
                        0 -> RequestLog.exportText()
                        1 -> BatteryBleLog.exportText("蓝牙电显 诊断日志\n----------------------------------------\n")
                        else -> NiuBleLog.exportText("小牛调压 诊断日志\n----------------------------------------\n")
                    }
                    os.write(text.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        WzAppBar(
            title = "日志", subtitle = "低频 · 排查问题时打开", onBack = onBack,
            actions = { WzBtn("导出", onClick = { exportLauncher.launch(fileNames[tab]) }, small = true, kind = WzBtnKind.Line) },
        )
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp)) {
            WzSegs(
                items = listOf("请求", "蓝牙", "小牛"), selected = tab,
                onSelect = { tab = it }, modifier = Modifier.fillMaxWidth(),
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 6.dp)) {
            if (entries.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("暂无日志", fontSize = 12.5.sp, color = Mut) }
                }
            } else {
                itemsIndexed(entries) { idx, line ->
                    val first = idx == 0
                    val last = idx == entries.lastIndex
                    val shape = RoundedCornerShape(
                        topStart = if (first) 16.dp else 0.dp, topEnd = if (first) 16.dp else 0.dp,
                        bottomStart = if (last) 16.dp else 0.dp, bottomEnd = if (last) 16.dp else 0.dp,
                    )
                    Column(Modifier.fillMaxWidth().clip(shape).background(CardBg).padding(horizontal = 12.dp)) {
                        LogRow(line)
                        if (!last) WzDivider()
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
            item {
                Text(meta[tab], fontSize = 11.5.sp, lineHeight = 17.sp, color = Mut, modifier = Modifier.padding(horizontal = 4.dp))
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("页面显示内存快照 · 导出为落盘全文", fontSize = 11.5.sp, color = Dim, modifier = Modifier.weight(1f))
                    Text(
                        "清空当前分段", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Bad,
                        modifier = Modifier.clickable {
                            when (tab) {
                                0 -> RequestLog.clear()
                                1 -> BatteryBleLog.clear()
                                else -> NiuBleLog.clear()
                            }
                            refreshTick++
                        }.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** 单条日志：首段（时间）加粗为正文色，其余等宽灰字 */
@Composable
private fun LogRow(line: String) {
    val sp = line.indexOf(' ')
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        if (sp > 0) {
            Text(line.substring(0, sp), fontSize = 10.5.sp, lineHeight = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Txt)
            Text(" " + line.substring(sp + 1), fontSize = 10.5.sp, lineHeight = 16.sp, fontFamily = Mono, color = Mut, modifier = Modifier.weight(1f))
        } else {
            Text(line, fontSize = 10.5.sp, lineHeight = 16.sp, fontFamily = Mono, color = Mut, modifier = Modifier.weight(1f))
        }
    }
}
