package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.isDarkTheme
import kotlinx.coroutines.launch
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
    var showSaveConfirm by remember { mutableStateOf(false) }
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
            Text("暂无数据 · 先在首页刷新，或检查下方电池编号", color = Mut, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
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

        snap.lng?.let { lng ->
            Spacer(Modifier.height(14.dp))
            val context = androidx.compose.ui.platform.LocalContext.current
            var locCopied by remember { mutableStateOf(false) }
            LaunchedEffect(locCopied) {
                if (locCopied) { kotlinx.coroutines.delay(2000); locCopied = false }
            }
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
                        Text(
                            coordText,
                            color = Txt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Text(
                            if (locCopied) "✓ 已复制" else "复制",
                            color = Acc, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("location", coordText))
                                    locCopied = true
                                }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        }

        Spacer(Modifier.height(16.dp))
        Text("账户与设置", color = Mut, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                // 登录账户(原独立卡合并入本卡,信息架构归组)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("登录账户", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (tokenValid) {
                                val m = AppStore.loginMobile
                                if (m.length == 11) "已登录 · " + m.take(3) + "****" + m.takeLast(4)
                                else "已登录 · " + AppStore.token.take(8) + "…"
                            } else "未登录 · 点击登录",
                            color = if (tokenValid) Acc else Warn,
                            fontSize = 12.5.sp,
                            modifier = Modifier.clickable(enabled = !tokenValid) { showSmsLogin = true },
                        )
                    }
                    val clipCtx = androidx.compose.ui.platform.LocalContext.current
                    if (tokenValid) {
                        var copiedToken by remember { mutableStateOf(false) }
                        LaunchedEffect(copiedToken) {
                            if (copiedToken) { kotlinx.coroutines.delay(2000); copiedToken = false }
                        }
                        Text(
                            if (copiedToken) "✓ 已复制" else "复制 Token",
                            color = Acc, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                val cm = clipCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("token", AppStore.token))
                                copiedToken = true
                            },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Line)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = sn,
                    onValueChange = { sn = it.uppercase().filter { ch -> ch in 'A'..'Z' || ch.isDigit() }.take(14) },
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
                Text("默认 60 秒 · 息屏后自动降为 5 分钟", color = Mut, fontSize = 12.sp)
                if (savedHint.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("✓ " + savedHint, color = Acc, fontSize = 12.5.sp)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showSaveConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("保存") }
            }
        }

        // ===== v0.8.0 电池控制（云端通道，与小程序一致）：MOS 放电 / 充电限流 / 鸣笛寻电池 =====
        if (tokenSet) {
            Spacer(Modifier.height(16.dp))
            Text("电池控制", color = Mut, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            BatteryControlCard(mosFromSnapshot = snap?.mosSwitch)
        }


        if (showSaveConfirm) {
            AlertDialog(
                onDismissRequest = { showSaveConfirm = false },
                title = { Text("确认保存电池设置") },
                text = { Text("编号：${sn.ifBlank { "（空）" }}\n刷新间隔：${intervalText.ifBlank { "60" }} 秒") },
                confirmButton = {
                    TextButton(onClick = {
                        if (sn.isBlank()) {
                            savedHint = "编号不能为空"
                        } else {
                            AppStore.batterySn = sn.trim()
                            intervalText.toIntOrNull()?.let { AppStore.intervalSec = it.coerceIn(15, 3600) }
                            savedHint = "已保存"
                            com.wenzhan.toolbox.core.battery.BatteryRepository.refresh()
                        }
                        showSaveConfirm = false
                    }) { Text("确认保存") }
                },
                dismissButton = { TextButton(onClick = { showSaveConfirm = false }) { Text("取消") } },
            )
        }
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
            // v0.8.0 修复:数字与单位改基线对齐(原 Alignment.Bottom 按字形下缘对齐,不同字号看起来高低错位)
            Row {
                Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.alignByBaseline())
                if (unit.isNotEmpty()) Text(unit, fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(start = 2.dp).alignByBaseline())
            }
            Text(label, fontSize = 11.5.sp, color = Mut)
        }
    }
}

/**
 * v0.8.0 电池控制卡（云端通道，与小程序当前版本一致，私售/租电通吃）：
 * MOS 放电开关（二次确认+任务轮询）、充电限流（档位+自定义）、鸣笛寻电池（15s 节流）。
 */
@Composable
private fun BatteryControlCard(mosFromSnapshot: Int?) {
    val scope = rememberCoroutineScope()
    var mosOn by remember { mutableStateOf<Boolean?>(null) } // null=未知
    var mosBusy by remember { mutableStateOf(false) }
    var mosMsg by remember { mutableStateOf("") }
    var showMosConfirm by remember { mutableStateOf<Boolean?>(null) }

    var chargeCur by remember { mutableStateOf<Int?>(null) }
    var customText by remember { mutableStateOf("") }
    var chargeMsg by remember { mutableStateOf("") }
    var gears by remember { mutableStateOf(listOf(5, 10, 15, 20)) }
    var maxCurrent by remember { mutableStateOf(20) }

    var whistleCd by remember { mutableStateOf(0) }
    var whistleMsg by remember { mutableStateOf("") }
    var specEntries by remember { mutableStateOf(emptyList<BatteryRepository.SpecEntry>()) }
    var showSpecDialog by remember { mutableStateOf(false) }
    var specOk by remember { mutableStateOf(true) }   // 规格拉取失败=false(档位/上限为缺省,提示用户)
    var showMos by remember { mutableStateOf(true) }  // 该电池是否支持 MOS 开关(getBatterySpec.showMosSwitch)
    var chargeBusy by remember { mutableStateOf(false) } // 限流设置防重
    var mosMsgOk by remember { mutableStateOf(true) }    // MOS 消息染色(成功 Acc/失败 Warn)

    // 快照刷新同步 MOS 状态（处理中不动，避免轮询期间被覆盖）
    LaunchedEffect(mosFromSnapshot) {
        if (!mosBusy && mosFromSnapshot != null) mosOn = mosFromSnapshot == 1
    }
    // 进入页面：三路并行恢复（审查 P2-10:MOS 恢复轮询最长 60s,不得阻塞限流读数与规格拉取）
    LaunchedEffect(Unit) {
        launch {
            runCatching {
                val taskType = BatteryRepository.mosOngoingTaskType()
                if (taskType != null) {
                    val targetOpen = taskType == 4
                    mosBusy = true
                    mosOn = targetOpen
                    mosMsgOk = true
                    mosMsg = "任务处理中…"
                    val r = BatteryRepository.mosWaitOngoing(targetOpen)
                    mosBusy = false
                    mosMsg = r.message
                    mosMsgOk = r.ok
                    if (r.ok) mosOn = targetOpen
                }
            }
        }
        launch { runCatching { chargeCur = BatteryRepository.chargeCurrent().first } }
        launch {
            runCatching {
                val specs = BatteryRepository.batterySpecs()
                specOk = specs.ok
                gears = specs.gearLevels
                maxCurrent = specs.maxCurrent
                showMos = specs.showMos
                specEntries = specs.entries
            }
        }
    }
    LaunchedEffect(whistleCd) {
        if (whistleCd > 0) {
            kotlinx.coroutines.delay(1000)
            whistleCd -= 1
        }
    }

    OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            // --- MOS 放电开关（审查 P0-1:showMosSwitch=false 的电池不渲染,与小程序一致） ---
            if (showMos) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MOS 放电", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Text(
                        when {
                            mosBusy -> "任务处理中…（约 5~30 秒）"
                            mosOn == true -> "已开启，可正常放电"
                            mosOn == false -> "已关闭，放电限制中"
                            else -> "状态未知，刷新后更新"
                        },
                        fontSize = 12.sp, color = Mut,
                    )
                }
                Switch(
                    checked = mosOn == true,
                    onCheckedChange = { target -> showMosConfirm = target },
                    enabled = loggedInCheck() && !mosBusy,
                )
            }
            if (mosMsg.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(mosMsg, fontSize = 12.sp, color = if (mosMsgOk) Acc else Warn)
            }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Line)
            Spacer(Modifier.height(12.dp))

            // --- 充电限流 ---
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("充电限流", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.width(8.dp))
                Text("当前 ${chargeCur?.let { "${it}A" } ?: "未知"}", fontSize = 12.sp, color = Mut)
            }
            if (!specOk) {
                Spacer(Modifier.height(4.dp))
                Text("规格获取失败，按默认档位处理", fontSize = 11.5.sp, color = Warn)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                gears.forEach { g ->
                    val capSelected = chargeCur == g
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (capSelected) Acc.copy(alpha = 0.15f) else Color.Transparent)
                            .border(1.dp, if (capSelected) Acc else Line, RoundedCornerShape(10.dp))
                            .clickable(enabled = loggedInCheck() && !chargeBusy) {
                                customText = g.toString()
                                scope.launch {
                                    chargeBusy = true
                                    val r = BatteryRepository.chargeCurrentSet(g, maxCurrent)
                                    chargeBusy = false
                                    chargeMsg = r.message
                                    if (r.ok) chargeCur = g
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${g}A",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (capSelected) Acc else Mut,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { customText = it.filter(Char::isDigit).take(3) },
                    label = { Text("自定义 1-$maxCurrent A", fontSize = 11.5.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        val v = customText.toIntOrNull() ?: return@OutlinedButton
                        scope.launch {
                            chargeBusy = true
                            val r = BatteryRepository.chargeCurrentSet(v, maxCurrent)
                            chargeBusy = false
                            chargeMsg = r.message
                            if (r.ok) chargeCur = v
                        }
                    },
                    enabled = loggedInCheck() && !chargeBusy && (customText.toIntOrNull() ?: 0) in 1..maxCurrent,
                ) { Text("设置", fontSize = 13.sp) }
            }
            if (chargeMsg.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(chargeMsg, fontSize = 12.sp, color = if (chargeMsg.contains("成功")) Acc else Warn)
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Line)
            Spacer(Modifier.height(12.dp))

            // --- 电池出厂信息（规格整图，getBatterySpec 同源） ---
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("电池出厂信息", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Text("电芯类型 / 串数 / 标称容量 / 保护值等规格说明", fontSize = 12.sp, color = Mut)
                }
                OutlinedButton(
                    onClick = { showSpecDialog = true },
                    enabled = specEntries.isNotEmpty(),
                ) { Text(if (specEntries.isEmpty()) "暂无" else "查看", fontSize = 13.sp) }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Line)
            Spacer(Modifier.height(12.dp))

            // --- 鸣笛寻电池 ---
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("鸣笛寻电池", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Text(
                        whistleMsg.ifEmpty { "电池鸣响数声，便于近场定位" },
                        fontSize = 12.sp, color = Mut,
                    )
                }
                Button(
                    onClick = {
                        scope.launch {
                            val r = BatteryRepository.whistle()
                            whistleMsg = if (r.ok) "已发送，听声寻电池" else r.message
                            if (r.ok) whistleCd = 15
                        }
                    },
                    enabled = loggedInCheck() && whistleCd <= 0,
                    colors = ButtonDefaults.buttonColors(containerColor = Acc, contentColor = if (isDarkTheme()) Color(0xFF0C1210) else Color.White),
                ) { Text(if (whistleCd > 0) "${whistleCd}s" else "鸣笛", fontSize = 13.sp) }
            }
        }
    }

    // 出厂参数面板：规格整图浏览（小程序同源 getBatterySpec）
    if (showSpecDialog && specEntries.isNotEmpty()) {
        SpecImageDialog(entries = specEntries, onDismiss = { showSpecDialog = false })
    }

    // MOS 二次确认（Q2 决策：防误触断电）
    showMosConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { showMosConfirm = null },
            title = { Text(if (target) "确认开启 MOS 放电" else "确认关闭 MOS 放电") },
            text = {
                Text(
                    if (target) "开启后电池恢复放电输出。"
                    else "关闭后电池将立即停止放电，连接的车辆会断电，确认继续？",
                    fontSize = 13.5.sp, lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMosConfirm = null
                    scope.launch {
                        mosBusy = true
                        mosMsgOk = true
                        mosMsg = "任务处理中…"
                        mosOn = target
                        val r = BatteryRepository.mosSet(target)
                        mosBusy = false
                        mosMsg = r.message
                        mosMsgOk = r.ok || r.message.contains("任务已提交")
                        if (!r.ok) BatteryRepository.refresh() // 失败时刷新回真实状态
                    }
                }) { Text("确认${if (target) "开启" else "关闭"}", color = Bad) }
            },
            dismissButton = { TextButton(onClick = { showMosConfirm = null }) { Text("取消") } },
        )
    }
}

/** 控制入口门槛：登录且已设编号（未登录卡片不渲染，这里兜底防御） */
private fun loggedInCheck(): Boolean =
    AppStore.token.isNotEmpty() && AppStore.batterySn.isNotEmpty()

/** 出厂参数面板：规格整图浏览（亮/暗自动选图 + 多型号切换），小程序电池信息页同源实现。v0.8.0 重绘：全宽圆角卡片，去系统弹窗厚边框。 */
@Composable
private fun SpecImageDialog(entries: List<BatteryRepository.SpecEntry>, onDismiss: () -> Unit) {
    val dark = isDarkTheme()
    var idx by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf("") }
    val entry = entries.getOrNull(idx)

    LaunchedEffect(entry?.model, dark) {
        val e = entry ?: return@LaunchedEffect
        loading = true
        err = ""
        val url = if (dark && e.darkUrl.isNotEmpty()) e.darkUrl else e.baseUrl
        bitmap = BatteryRepository.fetchSpecImage(url)
        loading = false
        if (bitmap == null) err = "规格图加载失败，请稍后重试"
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        OutlinedCard(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(20.dp)),
            colors = CardDefaults.outlinedCardColors(containerColor = CardBg),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column {
                // 顶栏:标题 + 关闭
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("电池出厂信息", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text("电芯类型 / 串数 / 标称容量 / 保护值", fontSize = 11.5.sp, color = Mut)
                    }
                    Text(
                        "关闭",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Acc,
                        modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                // 型号切换(多型号才显示)
                if (entries.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        entries.forEachIndexed { i, e ->
                            val sel = i == idx
                            Text(
                                e.model.ifBlank { "型号${i + 1}" },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Acc else Mut,
                                modifier = Modifier
                                    .border(1.dp, if (sel) Acc else Line, RoundedCornerShape(8.dp))
                                    .background(if (sel) Acc.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                    .clickable { idx = i },
                            )
                        }
                    }
                }
                // 规格整图(长图纵向滚动)
                Box(
                    Modifier
                        .padding(12.dp)
                        .fillMaxWidth()
                        .heightIn(max = 640.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Acc)
                            Spacer(Modifier.height(8.dp))
                            Text("加载规格图…", fontSize = 12.5.sp, color = Mut)
                        }
                        bitmap != null -> Column(
                            Modifier.verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(
                                bitmap = bitmap!!,
                                contentDescription = "电池出厂规格图",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                            )
                        }
                        else -> Text(err, fontSize = 13.sp, color = Warn, modifier = Modifier.padding(vertical = 30.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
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

@Composable
private fun freshnessColor(reportTime: Long): Color = when {
    reportTime == 0L -> Mut
    java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - reportTime) <= 5 -> Acc
    java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - reportTime) <= 30 -> Warn
    else -> Bad
}
