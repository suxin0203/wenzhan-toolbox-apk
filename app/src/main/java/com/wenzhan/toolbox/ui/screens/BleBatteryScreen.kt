package com.wenzhan.toolbox.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.blebattery.BatteryBleLog
import com.wenzhan.toolbox.core.blebattery.BatteryBleScanner
import com.wenzhan.toolbox.core.blebattery.BleBatteryParser
import com.wenzhan.toolbox.core.blebattery.GattProbeClient
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.components.InfoDot
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBadge
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzChevron
import com.wenzhan.toolbox.ui.components.WzDialog
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzRow
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Surface2
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.widget.BleWidgetService
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TIME_FMT = SimpleDateFormat("HH:mm:ss", Locale.CHINA)

/** 首页顶栏刷新按钮在蓝牙模式下的触发点：自增一次即重启扫描。 */
object BleBatteryRefresh {
    val tick = MutableStateFlow(0)
    fun trigger() { tick.value += 1 }
}

/** 品牌识别：编号前缀 HBB=小哈，其余按智霸（智霸展示在前）。 */
private fun brandOf(code: String): String = if (code.startsWith("HBB")) "小哈" else "智霸"

/** 编号脱敏（仅 UI 展示；日志保留全量供分析）：前 3 + **** + 后 3。 */
private fun maskCode(code: String): String = when {
    code.length <= 6 -> code.take(2) + "****"
    else -> code.take(3) + "****" + code.takeLast(3)
}

/** 电量阈值色：<20 红，20~30 黄，>30 强调色 */
@Composable
private fun socColor(soc: Int): Color = when {
    soc < 20 -> Bad
    soc <= 30 -> Warn
    else -> Acc
}

/** 蓝牙电显（原型 p-src-ble + scr-ble-adv）：进入自动扫描，展示附近电池实时电量；无连接、按广播设备名解析。 */
@Composable
fun BleBatteryContent() {
    val context = LocalContext.current
    val scanner = remember { BatteryBleScanner(context) }
    val prober = remember { GattProbeClient(context) }
    val probeState by prober.state.collectAsState()
    val scanning by scanner.scanning.collectAsState()
    val refreshTick by BleBatteryRefresh.tick.collectAsState()

    // 原始缓冲：扫描回调只写这里（不触发重组）；渲染走节流快照，避免列表闪烁
    val radios = remember { mutableMapOf<String, BatteryBleScanner.RadioEvent>() }
    var snapshot by remember { mutableStateOf<Map<String, BatteryBleScanner.RadioEvent>>(emptyMap()) }
    var codes by remember { mutableStateOf(loadCodes()) }
    var socFilterText by remember { mutableStateOf("") }
    var showFilterDialog by remember { mutableStateOf(false) }
    var suspectsExpanded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showAdv by remember { mutableStateOf(false) }
    var logTick by remember { mutableStateOf(0) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.openOutputStream(u)?.use { os ->
                    val header = "蓝牙电显 诊断日志\napp=v${com.wenzhan.toolbox.BuildConfig.VERSION_NAME} " +
                        "device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} android=${android.os.Build.VERSION.RELEASE}\n" +
                        "导出时间=${TIME_FMT.format(Date())}\n----------------------------------------\n"
                    os.write(BatteryBleLog.exportText(header).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess { message = "日志已导出" }
                .onFailure { message = "导出失败：${it.message}" }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.BLUETOOTH_SCAN] == true &&
            grants[Manifest.permission.BLUETOOTH_CONNECT] == true
        if (ok) {
            BatteryBleLog.i("PERMISSION", "蓝牙权限已授予")
            scanner.start()?.let { message = it } ?: run { message = "自动扫描中…" }
        } else {
            BatteryBleLog.e("PERMISSION", "用户拒绝蓝牙权限")
            message = "需要「附近的设备」权限才能扫描电池广播"
        }
    }

    /** 统一扫描入口：权限缺失先申请，蓝牙未开给出提示，启动成功立刻回显状态。 */
    fun startScanWithFeedback() {
        if (!scanner.permissionsOk()) {
            BatteryBleLog.w("PERMISSION", "缺少蓝牙权限,发起运行时申请")
            permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
            return
        }
        if (!scanner.bluetoothOn()) {
            message = "请先打开系统蓝牙"
            return
        }
        scanner.start()?.let { message = it } ?: run { message = "自动扫描中…" }
    }

    fun unbind(c: String) {
        codes = codes - c
        saveCodes(codes)
        BatteryBleLog.i("UNBIND", "解绑编号 code=$c")
    }

    fun bindCode(raw: String) {
        val c = raw.trim().uppercase()
        if (c.length < 4) {
            message = "编号太短，无法绑定"
            return
        }
        if (codes.contains(c)) {
            message = "该编号已在绑定列表中"
            return
        }
        codes = codes + c
        saveCodes(codes)
        BatteryBleLog.i("BIND", "绑定编号 code=$c 已绑定数=${codes.size}")
        message = "已绑定 ${maskCode(c)}"
    }

    // 进入页面自动扫描；离开页面自动停止（DisposableEffect）
    LaunchedEffect(Unit) {
        BatteryBleLog.i("PAGE_OPEN", "进入蓝牙电显页")
        startScanWithFeedback()
    }
    // 顶栏刷新：重启扫描（仅响应进入页面后的新触发，避免重进页面时被历史 tick 重新拉起）
    var handledRefreshTick by remember { mutableIntStateOf(refreshTick) }
    LaunchedEffect(refreshTick) {
        if (refreshTick == handledRefreshTick) return@LaunchedEffect
        handledRefreshTick = refreshTick
        scanner.stop()
        startScanWithFeedback()
    }
    // 高级与诊断页：日志会随扫描/探测持续追加，进入该页期间每秒刷新一次视图
    LaunchedEffect(showAdv) {
        if (showAdv) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                logTick++
            }
        }
    }
    LaunchedEffect(Unit) {
        scanner.events.collect { ev -> radios[ev.mac] = ev }
    }
    // 渲染节流：每 1.5 秒取一次缓冲快照（广播回调比人眼需要的密得多）
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1500)
            snapshot = radios.toMap()
        }
    }
    LaunchedEffect(Unit) {
        scanner.errors.collect { msg -> message = msg }
    }
    DisposableEffect(Unit) {
        onDispose {
            prober.cancel()
            scanner.stop()
            BatteryBleLog.i("PAGE_CLOSE", "离开页面,停止扫描")
        }
    }

    // 电池广播分类：已绑定 / 未绑定（电量降序稳定排序，满电在前）
    // 2026-12-09 租电款适配:soc 为 null 的仅编号广播(换电款)同样进主列表,可绑定、显示"电量未知"
    val socFilter = socFilterText.toIntOrNull()
    val batteryEvents = snapshot.values.filter { it.code != null }
    val bound = batteryEvents.filter { codes.contains(it.code!!.uppercase()) }
    val unbound = batteryEvents
        .filter { !codes.contains(it.code!!.uppercase()) }
        .filter { socFilter == null || it.soc == socFilter }
        .sortedWith(compareBy({ -(it.soc ?: 0) }, { if (brandOf(it.code!!) == "智霸") 0 else 1 }, { it.code!! }))
        .distinctBy { it.code } // 同一电池可能多个广播源（MAC 变化），按编号去重取最强信号
    // 疑似电池：名字像"编号+SOC+数字"但没通过严格解析（如位数不对），供兼容性观察
    val suspects = snapshot.values
        .filter { it.rawName != null && it.code == null && BleBatteryParser.looksLikeBattery(it.rawName) }
        .distinctBy { it.rawName }

    if (!showAdv) {
        // ================= 主列表 =================
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
            // 状态行：脉冲点 + 扫描中 + 右侧筛选胶囊
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                PulseDot(active = scanning)
                Spacer(Modifier.width(7.dp))
                Text(
                    if (scanning) "扫描中 · 附近电池 ${unbound.size + bound.size} 块" else "扫描未运行",
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (scanning) Txt else Dim,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.height(26.dp).clip(CircleShape).background(AccSoft).clickable { showFilterDialog = true }.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (socFilter == null) "筛选" else "筛选 · ${socFilter}%",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Acc,
                    )
                }
            }
            if (message.isNotEmpty()) {
                Text(message, fontSize = 12.sp, color = Acc, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))

            // ===== 已绑定 =====
            WzSecTitle("已绑定 · ${codes.size}", trailingContent = {
                Text(
                    if (scanning) "停止扫描" else "开始扫描",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Acc,
                    modifier = Modifier.clickable {
                        if (scanning) { scanner.stop(); message = "已停止扫描" }
                        else startScanWithFeedback()
                    }.padding(vertical = 2.dp),
                )
            })
            Spacer(Modifier.height(8.dp))
            if (codes.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface2).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("还没有绑定电池", fontSize = 12.sp, color = Mut) }
                Spacer(Modifier.height(8.dp))
            }
            codes.forEach { c ->
                val ev = batteryEvents.filter { it.code!!.uppercase() == c }.maxByOrNull { it.rssi }
                val soc = ev?.soc
                WzCard(tight = true, padding = 13.dp, modifier = Modifier.padding(bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WzBadge(brandOf(c))
                                Spacer(Modifier.width(7.dp))
                                Text(maskCode(c), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono)
                            }
                            Spacer(Modifier.height(4.dp))
                            if (ev != null) {
                                Text(
                                    "${ev.mac} · ${ev.rssi} dBm · ${TIME_FMT.format(Date(ev.timeMs))}" +
                                        if (ev.soc == null) " · 仅编号广播" else "",
                                    fontSize = 10.5.sp, color = Mut, fontFamily = Mono,
                                )
                            } else {
                                Text("尚未扫描到该电池广播", fontSize = 10.5.sp, color = Dim, fontFamily = Mono)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                WzBtn(
                                    "探测",
                                    onClick = {
                                        if (ev != null && prober.probe(ev.mac)) message = "深度探测中（只读+查询帧，完成自动断开）"
                                        else message = "已有探测在进行中，请等它结束"
                                    },
                                    small = true, kind = WzBtnKind.Line, enabled = ev != null && !probeState.busy,
                                )
                                WzBtn("解绑", onClick = { unbind(c) }, small = true, kind = WzBtnKind.Line)
                            }
                        }
                        if (soc != null) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("$soc", fontSize = 38.sp, lineHeight = 40.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = socColor(soc))
                                Text("%", fontSize = 13.sp, color = socColor(soc).copy(alpha = 0.7f), fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 5.dp))
                            }
                        } else {
                            Text("--%", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Mut, fontFamily = Mono)
                        }
                    }
                }
            }

            // ===== 附近的电池 =====
            WzSecTitle("附近的电池 · ${unbound.size}", trailing = if (socFilter != null) "已按 ${socFilter}% 筛选" else null)
            Spacer(Modifier.height(8.dp))
            if (unbound.isEmpty()) {
                WzCard(flat = true, tight = true) {
                    if (socFilter != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("当前筛选下没有匹配的电池 · ", fontSize = 11.5.sp, color = Mut)
                            Text("清除筛选", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Acc, modifier = Modifier.clickable { socFilterText = "" })
                        }
                    } else {
                        Text("附近暂无电池", fontSize = 11.5.sp, color = Mut)
                    }
                }
            }
            unbound.forEach { ev ->
                val code = ev.code!!
                // 租电款(仅编号无电量):品牌按规则表命中显示,未命中通用"电池";电量列显示 --%
                val brandLabel = if (ev.soc != null) brandOf(code)
                else com.wenzhan.toolbox.core.blebattery.BleBrandRules.brandOfCodeOnly(code) ?: "电池"
                WzCard(tight = true, radius = 15.dp, padding = 10.dp, modifier = Modifier.padding(bottom = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            WzBadge(brandLabel, tone = if (ev.soc != null) WzTone.Acc else WzTone.Line)
                            Spacer(Modifier.width(6.dp))
                            Text(maskCode(code), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt, maxLines = 1)
                        }
                        if (ev.soc != null) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("${ev.soc}", fontSize = 19.sp, lineHeight = 20.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = socColor(ev.soc!!))
                                Text("%", fontSize = 10.sp, color = socColor(ev.soc!!).copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("--%", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Mut, fontFamily = Mono)
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (ev.soc == null) {
                                WzBtn(
                                    "探测",
                                    onClick = {
                                        if (prober.probe(ev.mac)) message = "深度探测中（只读，完成自动断开）"
                                        else message = "已有探测在进行中，请等它结束"
                                    },
                                    small = true, kind = WzBtnKind.Line, enabled = !probeState.busy,
                                )
                            }
                            WzBtn("绑定", onClick = { bindCode(code) }, small = true)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${ev.mac} · ${ev.rssi} dBm · ${TIME_FMT.format(Date(ev.timeMs))}" + if (ev.soc == null) " · 仅编号广播" else "",
                        fontSize = 10.5.sp, color = Mut, fontFamily = Mono,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            // ===== 其他可能是电池（折叠）=====
            WzRow(
                title = "其他可能是电池 · ${suspects.size}",
                sub = "名字像电池，未通过解析",
                onClick = { suspectsExpanded = !suspectsExpanded },
                end = {
                    Icon(if (suspectsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = Mut, modifier = Modifier.size(18.dp))
                },
            )
            AnimatedVisibility(visible = suspectsExpanded) {
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (suspects.isEmpty()) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).padding(10.dp)) {
                            Text("暂无疑似设备", fontSize = 11.5.sp, color = Dim)
                        }
                    }
                    suspects.forEach { ev ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text("${ev.rawName ?: "(无名)"} · ${ev.mac} · ${ev.rssi} dBm", fontSize = 10.5.sp, color = Mut, fontFamily = Mono)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "高级与诊断", sub = "深度探测 · 自动刷新 · 诊断日志",
                icon = Icons.Outlined.Tune, iconTint = Txt,
                onClick = { showAdv = true; message = "" },
                end = { WzChevron() },
            )
        }
    } else {
        // ================= 高级与诊断（原型 scr-ble-adv）=================
        val phaseLabel = when (probeState.phase) {
            GattProbeClient.Phase.IDLE -> "空闲"
            GattProbeClient.Phase.CONNECTING -> "连接中"
            GattProbeClient.Phase.DISCOVERING -> "发现服务"
            GattProbeClient.Phase.READING -> "读取中"
            GattProbeClient.Phase.QUERYING -> "试探查询"
            GattProbeClient.Phase.NOTIFYING -> "监听中"
            GattProbeClient.Phase.DONE -> "已完成"
            GattProbeClient.Phase.FAILED -> "失败"
        }
        // 探测目标：优先选附近「仅编号广播」的未绑定电池（不受筛选影响），否则回退到已绑定电池中最强信号者
        val probeTarget = batteryEvents
            .filter { it.soc == null && !codes.contains(it.code!!.uppercase()) }
            .maxByOrNull { it.rssi }?.mac
            ?: codes.firstNotNullOfOrNull { c ->
                batteryEvents.filter { it.code!!.uppercase() == c }.maxByOrNull { it.rssi }?.mac
            }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
            WzAppBar(
                title = "高级与诊断", subtitle = "只读", onBack = { showAdv = false },
                actions = {
                    WzPill(
                        phaseLabel,
                        tone = when {
                            probeState.phase == GattProbeClient.Phase.FAILED -> WzTone.Warn
                            probeState.busy -> WzTone.Acc
                            else -> WzTone.Mute
                        },
                    )
                },
            )
            Column(Modifier.padding(top = 6.dp)) {
                // ===== 深度探测（GATT）=====
                WzCard(tight = true, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("深度探测（GATT）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.width(4.dp))
                        InfoDot("平时 APP 只做基础扫描（被动听电池广播），不连接任何设备。仅当附近列表出现「仅编号广播」的电池（如租电/换电款），你点它那行的「探测」按钮，才会主动连接该电池：读取它公开的数据格，并向电池的指令口发送几组常见的只读查询指令（如读取基本信息），收到任何应答都会记进诊断日志。不发送设置/解锁/控制类指令，完成自动断开。用途：分析这类电池的电量藏在哪。")
                        Spacer(Modifier.weight(1f))
                        WzBtn(
                            "开始探测", small = true, kind = WzBtnKind.Line,
                            enabled = probeTarget != null && !probeState.busy,
                            onClick = {
                                val mac = probeTarget ?: return@WzBtn
                                if (prober.probe(mac)) message = "深度探测中（只读+查询帧，完成自动断开）"
                                else message = "已有探测在进行中，请等它结束"
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (probeState.phase != GattProbeClient.Phase.IDLE) {
                        Text(
                            "${probeState.mac ?: "--"} · ${probeState.detail}" + if (probeState.phase == GattProbeClient.Phase.DONE) " · 已完成，结果在诊断日志" else "",
                            fontSize = 11.5.sp, color = if (probeState.phase == GattProbeClient.Phase.FAILED) Warn else Acc, fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        Text("暂无探测记录", fontSize = 11.5.sp, color = Dim)
                    }
                    if (message.isNotEmpty()) {
                        Text(message, fontSize = 11.5.sp, color = Acc, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))

                // ===== 桌面组件自动刷新 =====
                var widgetInterval by remember { mutableStateOf(AppStore.bleWidgetIntervalSec) }
                val opts = listOf(0 to "关闭", 5 to "5秒", 30 to "30秒", 60 to "1分", 300 to "5分")
                WzCard(tight = true, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("桌面组件自动刷新", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.width(4.dp))
                        // 长说明改问号点(大道至简):仅加桌面小组件的场景才需要开
                        InfoDot("开启后后台服务定时扫描并刷新蓝牙桌面小组件，通知栏会常驻提示；熄屏期间系统限制扫描，组件保持旧值。不加桌面小组件建议保持关闭。")
                        Spacer(Modifier.weight(1f))
                        Text("熄屏不扫", fontSize = 11.5.sp, color = Dim)
                    }
                    Spacer(Modifier.height(10.dp))
                    WzSegs(
                        items = opts.map { it.second },
                        selected = opts.indexOfFirst { it.first == widgetInterval }.coerceAtLeast(0),
                        onSelect = { i ->
                            val sec = opts[i].first
                            widgetInterval = sec
                            AppStore.bleWidgetIntervalSec = sec
                            if (sec > 0) BleWidgetService.start(context) else BleWidgetService.stop(context)
                        },
                        modifier = Modifier.fillMaxWidth(), small = true,
                    )
                }
                Spacer(Modifier.height(10.dp))

                // ===== 诊断日志 =====
                WzCard(tight = true, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("诊断日志", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WzBtn("分享", onClick = {
                                runCatching {
                                    val full = BatteryBleLog.exportText("蓝牙电显 诊断日志\n----------------------------------------\n")
                                    // Binder 事务上限约 1MB:日志跨会话累计可能超限,截尾保留最新部分防 TransactionTooLargeException 闪退
                                    val capped = if (full.length > 300_000)
                                        "…[日志过长已截尾,完整内容请用「导出」存文件]\n" + full.takeLast(300_000)
                                    else full
                                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, capped)
                                        putExtra(android.content.Intent.EXTRA_TITLE, "蓝牙电显诊断日志")
                                    }
                                    context.startActivity(android.content.Intent.createChooser(intent, "分享诊断日志"))
                                }.onFailure { message = "分享失败：${it.message}" }
                            }, small = true, kind = WzBtnKind.Line)
                            WzBtn("导出", onClick = {
                                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                                exportLauncher.launch("ble_battery_log_$ts.txt")
                            }, small = true, kind = WzBtnKind.Line)
                            WzBtn("清空", onClick = { BatteryBleLog.clear(); message = "日志已清空"; logTick++ }, small = true, kind = WzBtnKind.Line)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val lines = remember(logTick, probeState.phase, snapshot.size) { BatteryBleLog.all().takeLast(5).asReversed() }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).padding(horizontal = 11.dp, vertical = 9.dp)) {
                        if (lines.isEmpty()) {
                            Text("暂无诊断日志", fontSize = 10.5.sp, color = Dim, fontFamily = Mono)
                        }
                        lines.forEachIndexed { i, line ->
                            Row(Modifier.padding(vertical = 2.dp)) {
                                val sp = line.indexOf(' ')
                                if (sp > 0) {
                                    Text(line.substring(0, sp), fontSize = 10.5.sp, lineHeight = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Acc)
                                    Text(" " + line.substring(sp + 1), fontSize = 10.5.sp, lineHeight = 16.sp, fontFamily = Mono, color = Mut, modifier = Modifier.weight(1f))
                                } else {
                                    Text(line, fontSize = 10.5.sp, lineHeight = 16.sp, fontFamily = Mono, color = Mut)
                                }
                            }
                            if (i < lines.lastIndex) Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(1.dp).background(Line))
                        }
                    }
                }
            }
        }
    }

    // 筛选弹窗
    if (showFilterDialog) {
        var draft by remember { mutableStateOf(socFilterText) }
        WzDialog(
            title = "按电量筛选未绑定",
            body = "输入当前电量（如 79），只看匹配的未绑定电池；电量变了再换数字，两轮都命中的就是你的。",
            confirmText = "确定",
            onConfirm = { socFilterText = draft; showFilterDialog = false },
            dismissText = "清除",
            onDismiss = { socFilterText = ""; showFilterDialog = false },
            // 点外部/返回键仅关闭弹窗（保留原筛选），不清掉已应用的筛选值
            onDismissRequest = { showFilterDialog = false },
        ) {
            WzField(
                value = draft,
                onValueChange = { raw ->
                    val t = raw.filter(Char::isDigit).take(3)
                    draft = t.toIntOrNull()?.let { v -> if (v > 100) "100" else t } ?: t
                },
                placeholder = "电量 0-100（留空显示全部）", mono = true,
            )
        }
    }
}

/** 脉冲小圆点（原型 .dot.pulse） */
@Composable
private fun PulseDot(active: Boolean) {
    val color = if (active) Acc else Dim
    if (!active) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        return
    }
    val transition = rememberInfiniteTransition(label = "dot")
    val a by transition.animateFloat(
        initialValue = 1f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dotAlpha",
    )
    Box(Modifier.size(7.dp).alpha(a).clip(CircleShape).background(color))
}

// ---- 绑定列表持久化（JSON 数组 of 编号字符串）----
private fun loadCodes(): List<String> = runCatching {
    val arr = org.json.JSONArray(AppStore.bleBatteryCodes)
    (0 until arr.length()).map { arr.getString(it).uppercase() }
}.getOrDefault(emptyList())

private fun saveCodes(codes: List<String>) {
    AppStore.bleBatteryCodes = org.json.JSONArray(codes).toString()
    BatteryBleLog.i("SAVE", "绑定列表持久化 ${codes.size} 条: $codes")
}
