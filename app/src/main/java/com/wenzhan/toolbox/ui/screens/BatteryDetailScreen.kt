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
 * 电池详情（原型 scr-cells 概览 + scr-ctrl 控制）：
 * 概览 = 全部参数 / 单体电压 / 逐串读数 / 上次定位；控制 = MOS 放电 / 充电限流 / 出厂信息 / 鸣笛。
 */
@Composable
fun BatteryDetailScreen(onBack: () -> Unit, initialTab: Int = 0) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    val snap = state.snapshot
    val tokenSet = remember { AppStore.token.isNotEmpty() }
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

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
        Box(Modifier.padding(horizontal = 16.dp).padding(top = 2.dp, bottom = 4.dp)) {
            WzSegs(
                items = listOf("概览", "控制"), selected = tab, onSelect = { tab = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp)) {
            if (tab == 0) {
                if (snap == null) {
                    WzCard(tight = true) {
                        Text("暂无数据 · 先在首页刷新", color = Mut, fontSize = 12.5.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                    }
                } else {
                    OverviewContent(snap)
                }
            } else {
                if (tokenSet) {
                    BatteryControlCard(mosFromSnapshot = snap?.mosSwitch)
                } else {
                    WzCard(padding = 16.dp) {
                        Text("登录后可用电池控制", color = Mut, fontSize = 12.5.sp)
                    }
                }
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

/**
 * 电池控制（原型 scr-ctrl，云端通道，与小程序当前版本一致，私售/租电通吃）：
 * MOS 放电开关（二次确认+任务轮询）、充电限流（档位+自定义）、电池出厂信息、鸣笛寻电池（15s 节流）。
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
    var lastAction by remember { mutableStateOf("") }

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

    // ===== MOS 放电开关 =====
    if (showMos) {
        WzCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MOS 放电开关", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Text(
                        when {
                            mosBusy -> "任务处理中…（约 5~30 秒）"
                            mosOn == true -> "已开启，可正常放电"
                            mosOn == false -> "已关闭，放电限制中"
                            else -> "状态未知，刷新后更新"
                        },
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = when {
                            mosBusy -> Mut
                            mosOn == true -> Acc
                            mosOn == false -> Warn
                            else -> Mut
                        },
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                WzSwitch(
                    checked = mosOn == true,
                    onChange = { target -> if (loggedInCheck() && !mosBusy) showMosConfirm = target },
                    modifier = Modifier.then(if (!loggedInCheck() || mosBusy) Modifier else Modifier),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("切换需二次确认；关闭后电池立即停止放电，连接车辆会断电。", fontSize = 11.5.sp, lineHeight = 17.sp, color = Mut)
            if (mosMsg.isNotEmpty()) {
                Text(mosMsg, fontSize = 11.5.sp, color = if (mosMsgOk) Acc else Warn, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(com.wenzhan.toolbox.ui.theme.Line))
            Text(
                if (lastAction.isNotEmpty()) "上次操作 · $lastAction" else "上次操作 · 暂无",
                fontSize = 11.5.sp, color = Dim, modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
    }

    // ===== 充电限流 =====
    WzCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("充电限流", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
            WzPill("当前 ${chargeCur?.let { "${it}A" } ?: "未知"}")
        }
        if (!specOk) {
            Text("规格获取失败，按默认档位处理", fontSize = 11.5.sp, color = Warn, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            gears.forEach { g ->
                val capSelected = chargeCur == g
                WzChip(
                    "${g}A", selected = capSelected,
                    enabled = loggedInCheck() && !chargeBusy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        customText = g.toString()
                        scope.launch {
                            chargeBusy = true
                            val r = BatteryRepository.chargeCurrentSet(g, maxCurrent)
                            chargeBusy = false
                            chargeMsg = r.message
                            if (r.ok) { chargeCur = g; lastAction = "限流 ${g}A" }
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WzField(
                value = customText,
                onValueChange = { customText = it.filter(Char::isDigit).take(3) },
                placeholder = "自定义 1~$maxCurrent", mono = true, unit = "A",
                modifier = Modifier.weight(1f),
            )
            WzBtn(
                "设置", kind = WzBtnKind.Line,
                enabled = loggedInCheck() && !chargeBusy && (customText.toIntOrNull() ?: 0) in 1..maxCurrent,
                onClick = {
                    val v = customText.toIntOrNull() ?: return@WzBtn
                    scope.launch {
                        chargeBusy = true
                        val r = BatteryRepository.chargeCurrentSet(v, maxCurrent)
                        chargeBusy = false
                        chargeMsg = r.message
                        if (r.ok) { chargeCur = v; lastAction = "限流 ${v}A" }
                    }
                },
            )
        }
        if (chargeMsg.isNotEmpty()) {
            Text(chargeMsg, fontSize = 11.5.sp, color = if (chargeMsg.contains("成功")) Acc else Warn, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Spacer(Modifier.height(10.dp))

    // ===== 电池出厂信息 =====
    WzRow(
        title = "电池出厂信息", sub = "电芯类型 / 串数 / 标称容量 / 保护值",
        icon = Icons.Outlined.Description, iconTint = Txt,
        onClick = { if (specEntries.isNotEmpty()) showSpecDialog = true },
        end = { WzBtn(if (specEntries.isEmpty()) "暂无" else "查看", onClick = { if (specEntries.isNotEmpty()) showSpecDialog = true }, small = true, kind = WzBtnKind.Line, enabled = specEntries.isNotEmpty()) },
    )
    Spacer(Modifier.height(8.dp))

    // ===== 鸣笛寻电池 =====
    WzRow(
        title = "鸣笛寻电池", sub = whistleMsg.ifEmpty { "电池鸣响数声，便于近场定位" },
        icon = Icons.Outlined.VolumeUp, iconTint = Txt,
        onClick = {
            if (loggedInCheck() && whistleCd <= 0) scope.launch {
                val r = BatteryRepository.whistle()
                whistleMsg = if (r.ok) "已发送，听声寻电池" else r.message
                if (r.ok) { whistleCd = 15; lastAction = "鸣笛" }
            }
        },
        end = {
            WzBtn(
                if (whistleCd > 0) "${whistleCd}s" else "鸣笛",
                onClick = {
                    if (loggedInCheck() && whistleCd <= 0) scope.launch {
                        val r = BatteryRepository.whistle()
                        whistleMsg = if (r.ok) "已发送，听声寻电池" else r.message
                        if (r.ok) { whistleCd = 15; lastAction = "鸣笛" }
                    }
                },
                small = true, enabled = loggedInCheck() && whistleCd <= 0,
            )
        },
    )
    Spacer(Modifier.height(12.dp))
    WzSecTitle("最近反馈", trailing = lastAction.ifEmpty { "暂无操作记录" })

    // 出厂参数面板：规格整图浏览（小程序同源 getBatterySpec）
    if (showSpecDialog && specEntries.isNotEmpty()) {
        SpecImageDialog(entries = specEntries, onDismiss = { showSpecDialog = false })
    }

    // MOS 二次确认（Q2 决策：防误触断电）
    showMosConfirm?.let { target ->
        WzDialog(
            title = if (target) "确认开启 MOS 放电" else "确认关闭 MOS 放电",
            body = if (target) "开启后电池恢复放电输出。" else "关闭后电池将立即停止放电，连接的车辆会断电，确认继续？",
            confirmText = "确认${if (target) "开启" else "关闭"}",
            onConfirm = {
                showMosConfirm = null
                scope.launch {
                    val prev = mosOn
                    mosBusy = true
                    mosMsgOk = true
                    mosMsg = "任务处理中…"
                    mosOn = target
                    val r = BatteryRepository.mosSet(target)
                    mosBusy = false
                    mosMsg = r.message
                    mosMsgOk = r.ok || r.message.contains("任务已提交")
                    if (r.ok) {
                        lastAction = "MOS ${if (target) "开启" else "关闭"}"
                    } else {
                        mosOn = prev // 失败回滚乐观状态，避免快照未变时 LaunchedEffect 不重跑而残留错误开关态
                        BatteryRepository.refresh() // 失败时刷新回真实状态
                    }
                }
            },
            onDismiss = { showMosConfirm = null },
        )
    }
}

/** 控制入口门槛：登录且已设编号（未登录卡片不渲染，这里兜底防御） */
private fun loggedInCheck(): Boolean =
    AppStore.token.isNotEmpty() && AppStore.batterySn.isNotEmpty()

/** 出厂参数面板（原型 scr-spec）：规格整图浏览（亮/暗自动选图 + 多型号切换），小程序电池信息页同源实现。 */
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
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(22.dp)).background(CardBg),
        ) {
            // 顶栏:返回 + 标题 + 关闭
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WzIconBtn(Icons.Filled.KeyboardArrowLeft, onDismiss, contentDescription = "关闭")
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("电池出厂信息", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
                    Text("电芯类型 / 串数 / 标称容量 / 保护值", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Mut)
                }
            }
            // 型号切换(多型号才显示)
            if (entries.size > 1) {
                Spacer(Modifier.height(10.dp))
                WzSegs(
                    items = entries.mapIndexed { i, e -> e.model.ifBlank { "型号${i + 1}" } },
                    selected = idx, onSelect = { idx = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp), small = true,
                )
            }
            // 规格整图(长图纵向滚动)
            Box(
                Modifier.padding(12.dp).fillMaxWidth().heightIn(max = 620.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Acc)
                        Spacer(Modifier.height(8.dp))
                        Text("加载规格图…", fontSize = 12.5.sp, color = Mut)
                    }
                    bitmap != null -> Column(
                        Modifier.verticalScroll(rememberScrollState()).clip(RoundedCornerShape(16.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bitmap = bitmap!!,
                            contentDescription = "电池出厂规格图",
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth,
                        )
                    }
                    else -> Text(err, fontSize = 12.5.sp, color = Warn, modifier = Modifier.padding(vertical = 30.dp))
                }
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
