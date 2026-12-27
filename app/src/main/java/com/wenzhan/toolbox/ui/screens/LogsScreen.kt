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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.blebattery.BatteryBleLog
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt

/**
 * v0.8.3 三合一日志页：请求 / 蓝牙 / 小牛 三个分段，上限、落盘文件与导出内容随分段切换。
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
        "内存最近 500 条 · 导出为落盘全文",
        "内存最近 4000 条 · 超 4MB 归档 .old",
        "内存最近 1500 条 · 导出为落盘全文",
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

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("日志", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
            Spacer(Modifier.weight(1f))
            Text(
                "导出",
                color = Acc,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .clickable { exportLauncher.launch(fileNames[tab]) }
            )
            Text(
                "清空",
                color = Mut,
                fontSize = 13.sp,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .clickable {
                        when (tab) {
                            0 -> RequestLog.clear()
                            1 -> BatteryBleLog.clear()
                            else -> NiuBleLog.clear()
                        }
                        refreshTick++
                    }
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(14.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("请求", "蓝牙", "小牛").forEachIndexed { idx, label ->
                val on = tab == idx
                Box(
                    Modifier.weight(1f).height(34.dp)
                        .background(if (on) Acc.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(11.dp))
                        .clickable { tab = idx },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Acc else Mut)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(meta[tab], color = Mut, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        if (entries.isEmpty()) {
            Text("暂无日志", color = Mut, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        }
        LazyColumn {
            items(entries) { line ->
                Text(
                    line,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = Color(0xFFB8C1D0),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
                )
            }
        }
    }
}
