package com.wenzhan.toolbox.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Warn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BatteryDetailScreen(onBack: () -> Unit) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    val snap = state.snapshot
    // 电池设置（从设置页迁入：编号 + 刷新间隔，手动点保存生效，避免误触改错）
    var sn by remember { mutableStateOf(AppStore.batterySn) }
    var intervalText by remember { mutableStateOf(AppStore.intervalSec.toString()) }
    var savedHint by remember { mutableStateOf("") }
    // v0.7.1 登录账户行(自设置页迁入):未登录可就地登录,已登录可复制 Token
    var tokenSet by remember { mutableStateOf(AppStore.token.isNotEmpty()) }
    var showSmsLogin by remember { mutableStateOf(false) }
    var showTokenLogin by remember { mutableStateOf(false) }
    // token 失效感知:后台刷新发现过期会清 AppStore.token,账户行随之降级为未登录(防复制空 token)
    val tokenValid = tokenSet && !state.expired && AppStore.token.isNotEmpty()
    LaunchedEffect(savedHint) {
        if (savedHint.isNotEmpty()) {
            kotlinx.coroutines.delay(2000)
            savedHint = ""
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("电池详情", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(8.dp))

        if (snap == null) {
            Text("暂无数据，请先在首页刷新；或在下方电池设置里确认编号后刷新", color = Mut, modifier = Modifier.padding(8.dp))
        }

        if (snap != null) {

        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("智霸锂电${if (snap.typeName.isNotEmpty()) " · " + snap.typeName else ""}", color = Mut, fontSize = 13.5.sp)
                    Text(freshnessLabel(snap.reportTime), color = freshnessColor(snap.reportTime), fontSize = 13.5.sp)
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    // 左：关键信息
                    Column(Modifier.weight(1f)) {
                        KvRow("编号", AppStore.batterySn.ifBlank { "--" })
                        KvRow("总电压", BatteryFormat.voltageV(snap.voltage) + " V")
                        KvRow("上报时间", SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(snap.reportTime)))
                        // 登录账户行(与小程序同款脱敏:前3+****+后4)
                        val clipCtx = androidx.compose.ui.platform.LocalContext.current
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("登录账户", color = Mut, fontSize = 13.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (tokenValid) {
                                        val m = AppStore.loginMobile
                                        if (m.length == 11) "已登录 · ${m.take(3)}****${m.takeLast(4)}"
                                        else "已登录 · ${AppStore.token.take(8)}…"
                                    } else "未登录 · 点击登录",
                                    color = if (tokenValid) Acc else Warn,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable(enabled = !tokenValid) { showSmsLogin = true },
                                )
                                if (tokenValid) {
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "复制 Token",
                                        color = Acc, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            val cm = clipCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("token", AppStore.token))
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    // 右：百分比尽可能大（最主要的指标）
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${snap.volume}", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = Txt, lineHeight = 50.sp)
                        Text("%", fontSize = 20.sp, color = Acc, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("单体电压 · ${snap.cells.size} 串", color = Mut, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(12.dp)) {
                if (snap.cells.isEmpty()) {
                    Text("无单体数据", color = Mut, fontSize = 13.5.sp)
                } else {
                    val min = snap.cells.min()
                    val max = snap.cells.max()
                    Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                        snap.cells.forEach { v ->
                            val h = 10 + ((v - min).toFloat() / ((max - min).takeIf { it > 0 } ?: 1)) * 62
                            Box(
                                Modifier.weight(1f).height(h.dp)
                                    .background(if (v == min) Warn else Acc, RoundedCornerShape(3.dp))
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("1", color = Color(0xFF5C6575), fontSize = 11.5.sp)
                        Text("最低 ${min / 1000.0}V", color = Mut, fontSize = 11.5.sp)
                        Text("最高 ${max / 1000.0}V", color = Mut, fontSize = 11.5.sp)
                        Text("${snap.cells.size}", color = Color(0xFF5C6575), fontSize = 11.5.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("全部参数", color = Mut, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParamCell(Modifier.weight(1f), BatteryFormat.currentA(snap.current), "电流", "A")
            ParamCell(Modifier.weight(1f), BatteryFormat.voltageV(snap.voltage), "电压", "V")
            ParamCell(Modifier.weight(1f), BatteryFormat.capacityAh(snap.capacity), "剩余容量", "Ah")
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParamCell(Modifier.weight(1f), snap.cycle, "累计循环", "次")
            ParamCell(Modifier.weight(1f), snap.soh, "健康度", "%")
            ParamCell(Modifier.weight(1f), BatteryFormat.tempC(snap.temp), "电芯温度", "°C")
        }

        snap.lng?.let { lng ->
            Spacer(Modifier.height(14.dp))
            val context = androidx.compose.ui.platform.LocalContext.current
            val coordText = snap.lat?.let { BatteryFormat.coordText(lng, it) }
                ?: String.format(java.util.Locale.US, "%.6f", lng)
            OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Text("上次定位", color = Mut, fontSize = 12.5.sp)
                    Spacer(Modifier.height(7.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(coordText, color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(
                            "复制",
                            color = Acc, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .clickable {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("location", coordText))
                                }
                                .padding(start = 8.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        }

        Spacer(Modifier.height(16.dp))
        Text("电池设置", color = Mut, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = sn,
                    onValueChange = { sn = it.trim() },
                    label = { Text("电池编号 batterySn") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("自动刷新间隔", color = Mut, fontSize = 13.5.sp)
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { raw ->
                            intervalText = raw.filter(Char::isDigit).take(4)
                        },
                        modifier = Modifier.width(110.dp),
                        singleLine = true,
                        trailingIcon = { Text("秒", fontSize = 12.5.sp, color = Mut) }
                    )
                }
                Text("点保存后生效；默认 60 秒；息屏后自动降为 5 分钟", color = Mut, fontSize = 12.sp)
                if (savedHint.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("✓ " + savedHint, color = Acc, fontSize = 12.5.sp)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (sn.isNotBlank()) AppStore.batterySn = sn.trim()
                        intervalText.toIntOrNull()?.let { AppStore.intervalSec = it.coerceIn(15, 3600) }
                        savedHint = "已保存"
                        com.wenzhan.toolbox.core.battery.BatteryRepository.refresh()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("保存") }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("* chargePower / remainingCapacity 单位待真机比对确认，先按接口原值换算显示。", color = Color(0xFF5C6575), fontSize = 12.sp)

        if (showSmsLogin) {
            SmsLoginDialog(
                onDismiss = { showSmsLogin = false },
                onLoginSuccess = { showSmsLogin = false; tokenSet = AppStore.token.isNotEmpty() },
                onSwitchToToken = { showSmsLogin = false; showTokenLogin = true },
            )
        }
        if (showTokenLogin) {
            TokenLoginDialog(
                onDismiss = { showTokenLogin = false; tokenSet = AppStore.token.isNotEmpty() },
                onSwitchToSms = { showTokenLogin = false; showSmsLogin = true },
            )
        }
    }
}

@Composable
private fun KvRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = Mut, fontSize = 13.sp)
        Text(v, color = Txt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ParamCell(modifier: Modifier, value: String, label: String, unit: String = "") {
    OutlinedCard(modifier, colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) { Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt); Text(unit, fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(start = 2.dp, bottom = 1.dp)) }
            Text(label, fontSize = 11.5.sp, color = Mut)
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

@Composable
private fun freshnessColor(reportTime: Long): Color = when {
    reportTime == 0L -> Mut
    java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - reportTime) <= 5 -> Acc
    java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - reportTime) <= 30 -> Warn
    else -> Bad
}
