package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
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
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.isDarkTheme
import kotlinx.coroutines.launch

/**
 * 电池控制（原型 scr-ctrl，独立一页，从首页「控制」进入）：
 * MOS 放电开关（二次确认+任务轮询）、充电限流（档位+自定义）、电池出厂信息、鸣笛寻电池（15s 节流）。
 */
@Composable
fun BatteryControlScreen(onBack: () -> Unit) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    val snap = state.snapshot
    val loggedIn = remember { loggedInCheck() }
    val vol = snap?.let { BatteryFormat.voltageV(it.voltage) } ?: "--"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(
            title = "电池控制", onBack = onBack,
            actions = { if (snap != null) WzPill("${snap.volume}% · ${vol}V") },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp)) {
            if (!loggedIn) {
                WzCard(padding = 20.dp) {
                    Text("电池控制需要智霸账户与电池编号", fontSize = 12.5.sp, color = Mut, modifier = Modifier.fillMaxWidth())
                }
            } else {
                BatteryControlCard(mosFromSnapshot = snap?.mosSwitch, tempRaw = snap?.temp)
            }
        }
    }
}

/**
 * 电池控制（原型 scr-ctrl，云端通道，与小程序当前版本一致，私售/租电通吃）：
 * MOS 放电开关（二次确认+任务轮询）、充电限流（档位+自定义）、电池出厂信息、鸣笛寻电池（15s 节流）。
 */
@Composable
private fun BatteryControlCard(mosFromSnapshot: Int?, tempRaw: String?) {
    val scope = rememberCoroutineScope()
    val tempC = tempRaw?.let { BatteryFormat.tempC(it).toDoubleOrNull() }
    val tempCold = tempC != null && tempC < BatteryFormat.TEMP_COLD_BELOW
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
    var pendingChargeSet by remember { mutableStateOf<Int?>(null) } // 充电限流二次确认
    var showWhistleConfirm by remember { mutableStateOf(false) }      // 鸣笛二次确认
    var whistleBusy by remember { mutableStateOf(false) }             // 鸣笛请求进行中（防连点重发）

    // 限流实际写入（确认后调用）
    fun applyChargeCurrent(v: Int) {
        customText = v.toString()
        scope.launch {
            chargeBusy = true
            val r = BatteryRepository.chargeCurrentSet(v, maxCurrent)
            chargeBusy = false
            chargeMsg = r.message
            if (r.ok) { chargeCur = v; lastAction = "限流 ${v}A" }
        }
    }

    // 鸣笛实际发送（确认后调用；whistleBusy 防止回包前重复弹窗/重发）
    fun fireWhistle() {
        if (whistleBusy) return
        whistleBusy = true
        scope.launch {
            try {
                val r = BatteryRepository.whistle()
                whistleMsg = if (r.ok) "已发送，听声寻电池" else r.message
                if (r.ok) { whistleCd = 15; lastAction = "鸣笛" }
            } finally {
                whistleBusy = false
            }
        }
    }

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
            if (mosMsg.isNotEmpty()) {
                Text(mosMsg, fontSize = 11.5.sp, color = if (mosMsgOk) Acc else Warn, modifier = Modifier.padding(top = 6.dp))
            }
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
        if (tempCold) {
            Text(
                "电芯温度 ${BatteryFormat.tempC(tempRaw ?: "")}°C · 低于 12°C 不建议大电流充电",
                fontSize = 11.5.sp, color = Warn, modifier = Modifier.padding(top = 4.dp),
            )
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
                        if (loggedInCheck() && !chargeBusy && chargeCur != g) pendingChargeSet = g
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
                    if (loggedInCheck() && !chargeBusy && chargeCur != v) pendingChargeSet = v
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
            if (loggedInCheck() && whistleCd <= 0 && !whistleBusy) showWhistleConfirm = true
        },
        end = {
            WzBtn(
                if (whistleCd > 0) "${whistleCd}s" else "鸣笛",
                onClick = {
                    if (loggedInCheck() && whistleCd <= 0 && !whistleBusy) showWhistleConfirm = true
                },
                small = true, enabled = loggedInCheck() && whistleCd <= 0 && !whistleBusy,
            )
        },
    )
    Spacer(Modifier.height(12.dp))
    WzSecTitle("最近反馈", trailing = lastAction.ifEmpty { "暂无操作记录" })

    // 出厂参数面板：规格整图浏览（小程序同源 getBatterySpec）
    if (showSpecDialog && specEntries.isNotEmpty()) {
        SpecImageDialog(entries = specEntries, onDismiss = { showSpecDialog = false })
    }

    // 充电限流二次确认（防误触改小/改大电流）
    pendingChargeSet?.let { target ->
        WzDialog(
            title = "设置充电限流为 ${target}A？",
            body = buildString {
                append("当前 ${chargeCur?.let { "${it}A" } ?: "未知"} → ${target}A")
                if (tempCold) append("\n当前电芯温度 ${BatteryFormat.tempC(tempRaw ?: "")}°C，低于 12°C 不建议大电流充电。")
            },
            confirmText = "确认设置",
            onConfirm = {
                pendingChargeSet = null
                applyChargeCurrent(target)
            },
            onDismiss = { pendingChargeSet = null },
        )
    }

    // 鸣笛二次确认（防误触半夜鸣笛）
    if (showWhistleConfirm) {
        WzDialog(
            title = "鸣笛寻电池？",
            body = "电池会鸣笛数声，确认现在发送？",
            confirmText = "鸣笛",
            onConfirm = {
                showWhistleConfirm = false
                fireWhistle()
            },
            onDismiss = { showWhistleConfirm = false },
        )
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
