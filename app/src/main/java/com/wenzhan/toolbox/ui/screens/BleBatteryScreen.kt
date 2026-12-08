package com.wenzhan.toolbox.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wenzhan.toolbox.core.blebattery.BatteryBleLog
import com.wenzhan.toolbox.core.blebattery.BatteryBleScanner
import com.wenzhan.toolbox.core.blebattery.BleBatteryParser
import com.wenzhan.toolbox.core.blebattery.GattProbeClient
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.widget.BleWidgetService
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TIME_FMT = SimpleDateFormat("HH:mm:ss", Locale.CHINA)

/** 品牌识别：编号前缀 HBB=小哈，其余按智霸（智霸展示在前）。 */
private fun brandOf(code: String): String = if (code.startsWith("HBB")) "小哈" else "智霸"

/** 编号脱敏（仅 UI 展示；日志保留全量供分析）：前 3 + **** + 后 3。 */
private fun maskCode(code: String): String = when {
    code.length <= 6 -> code.take(2) + "****"
    else -> code.take(3) + "****" + code.takeLast(3)
}

/** 蓝牙电显（内测）：进入自动扫描，展示附近电池实时电量；无连接、按广播设备名解析。
 *  v0.7.1 起作为电池页的「蓝牙模式」嵌入 HomeScreen（不再独立成 tab/路由）。 */
@Composable
fun BleBatteryContent() {
    val context = LocalContext.current
    val scanner = remember { BatteryBleScanner(context) }
    val prober = remember { GattProbeClient(context) }
    val probeState by prober.state.collectAsState()
    val scanning by scanner.scanning.collectAsState()

    // 原始缓冲：扫描回调只写这里（不触发重组）；渲染走节流快照，避免列表闪烁
    val radios = remember { mutableMapOf<String, BatteryBleScanner.RadioEvent>() }
    var snapshot by remember { mutableStateOf<Map<String, BatteryBleScanner.RadioEvent>>(emptyMap()) }
    var codes by remember { mutableStateOf(loadCodes()) }
    var socFilterText by remember { mutableStateOf("") }
    var showFilterDialog by remember { mutableStateOf(false) }
    var unboundExpanded by remember { mutableStateOf(true) }
    var suspectsExpanded by remember { mutableStateOf(false) }
    var logExpanded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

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
                message = "日志已导出"
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.BLUETOOTH_SCAN] == true &&
            grants[Manifest.permission.BLUETOOTH_CONNECT] == true
        if (ok) {
            BatteryBleLog.i("PERMISSION", "蓝牙权限已授予")
            scanner.start()?.let { message = it }
        } else {
            BatteryBleLog.e("PERMISSION", "用户拒绝蓝牙权限")
            message = "需要「附近的设备」权限才能扫描电池广播"
        }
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
        if (!scanner.permissionsOk()) {
            permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
        } else if (!scanner.bluetoothOn()) {
            message = "请先打开系统蓝牙"
        } else {
            scanner.start()?.let { message = it } ?: run { message = "自动扫描中…" }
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

    Column(
        // 水平边距由外层(电池页模式容器)统一提供;底部留白让内容滚出玻璃底栏
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)
    ) {
        // 功能行：筛选入口（标题/内测徽章/模式切换已在电池页顶栏）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Text(
                if (socFilter == null) "筛选" else "筛选·${socFilter}%",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Acc,
                modifier = Modifier.clickable { showFilterDialog = true }.padding(6.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (scanning) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Acc)
                Spacer(Modifier.width(8.dp))
                Text("扫描中 · 附近电池 ${unbound.size + bound.size} 块", fontSize = 12.5.sp, color = Mut)
            } else {
                Text("扫描未运行", fontSize = 12.5.sp, color = Dim)
            }
            Spacer(Modifier.weight(1f))
            if (socFilter != null) {
                Text("清除筛选", fontSize = 12.5.sp, color = Warn, modifier = Modifier.clickable { socFilterText = "" })
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(message, fontSize = 12.5.sp, color = Acc, lineHeight = 17.sp)
        }
        Spacer(Modifier.height(14.dp))

        // ===== 已绑定电池（大卡：核心展示，不折叠）=====
        SectionLabel("已绑定电池")
        if (codes.isEmpty()) {
            Text("暂无绑定，扫描后在下方列表点「绑定」即可", color = Dim, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
        }
        codes.forEach { c ->
            val ev = batteryEvents.filter { it.code!!.uppercase() == c }.maxByOrNull { it.rssi }
            val soc = ev?.soc
            OutlinedCard(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(brandOf(c), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Acc)
                            Spacer(Modifier.width(6.dp))
                            Text(maskCode(c), fontSize = 13.5.sp, color = Mut)
                        }
                        Spacer(Modifier.height(6.dp))
                        if (ev != null) {
                            Text(
                                "${ev.mac} · ${ev.rssi}dBm · ${TIME_FMT.format(Date(ev.timeMs))}" +
                                    // 租电款(仅编号广播):标明电量未知的原因
                                    if (ev.soc == null) " · 仅编号广播（该型号广播不含电量）" else "",
                                fontSize = 12.sp, color = Mut,
                            )
                        } else {
                            Text("尚未扫描到该电池广播", fontSize = 12.sp, color = Dim)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("解绑", fontSize = 12.5.sp, color = Dim, modifier = Modifier.clickable { unbind(c) })
                            // 深度探测:已绑定卡也可探测(协议调查用,如私售款家族协议验证)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                "探测",
                                fontSize = 12.5.sp,
                                color = if (ev != null && !probeState.busy) Acc else Dim,
                                modifier = Modifier
                                    .clickable(enabled = ev != null && !probeState.busy) {
                                        if (prober.probe(ev!!.mac)) message = "深度探测中（只读+查询帧，完成自动断开）"
                                        else message = "已有探测在进行中，请等它结束"
                                    },
                            )
                        }
                    }
                    if (soc != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "$soc",
                                fontSize = 80.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    soc < 20 -> Color(0xFFC0392F)
                                    soc <= 30 -> Color(0xFFB26A00)
                                    else -> Acc
                                },
                                lineHeight = 72.sp,
                            )
                            Text("%", fontSize = 22.sp, color = Mut, modifier = Modifier.padding(bottom = 16.dp, start = 2.dp))
                        }
                    } else {
                        Text("--%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Dim)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        // ===== 未绑定电池（紧凑 + 可折叠）=====
        Row(
            Modifier.fillMaxWidth().clickable { unboundExpanded = !unboundExpanded }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(13.dp).background(Acc, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text("附近的电池（未绑定）", color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("${unbound.size} 块", color = Dim, fontSize = 12.5.sp)
            Spacer(Modifier.weight(1f))
            Text(if (unboundExpanded) "▴ 收起" else "▾ 展开", color = Mut, fontSize = 12.5.sp)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedVisibility(visible = unboundExpanded, enter = androidx.compose.animation.expandVertically(animationSpec = tween(220)), exit = androidx.compose.animation.shrinkVertically(animationSpec = tween(220))) {
            OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                    if (unbound.isEmpty()) {
                        Text(
                            "附近暂无电池广播 · 确认电池已开机",
                            color = Mut, fontSize = 13.5.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        )
                    }
                    unbound.forEach { ev ->
                        // 租电款(仅编号无电量):品牌按规则表命中显示,未命中通用"电池";电量列显示 --%
                        val brandLabel = if (ev.soc != null) brandOf(ev.code!!)
                        else com.wenzhan.toolbox.core.blebattery.BleBrandRules.brandOfCodeOnly(ev.code!!) ?: "电池"
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(brandLabel, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Acc)
                                    Spacer(Modifier.width(6.dp))
                                    Text(maskCode(ev.code!!), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                                }
                                Text("${ev.mac} · ${ev.rssi}dBm · ${TIME_FMT.format(Date(ev.timeMs))}" + if (ev.soc == null) " · 仅编号广播" else "", fontSize = 11.5.sp, color = Mut)
                            }
                            if (ev.soc != null) {
                                Text(
                                    "${ev.soc}%",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        (ev.soc ?: 0) < 20 -> Color(0xFFC0392F)
                                        (ev.soc ?: 0) <= 30 -> Color(0xFFB26A00)
                                        else -> Acc
                                    },
                                )
                            } else {
                                Text("--%", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Dim)
                            }
                            Spacer(Modifier.width(8.dp))
                            // 深度探测入口(仅"仅编号广播"的租电款显示;默认不运行,手动触发,只读)
                            if (ev.soc == null) {
                                OutlinedButton(
                                    onClick = {
                                        if (prober.probe(ev.mac)) {
                                            message = "深度探测中（只读，完成自动断开）"
                                        } else {
                                            message = "已有探测在进行中，请等它结束"
                                        }
                                    },
                                    enabled = !probeState.busy,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                ) { Text("探测", fontSize = 12.5.sp) }
                                Spacer(Modifier.width(6.dp))
                            }
                            OutlinedButton(onClick = { bindCode(ev.code!!) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
                                Text("绑定", fontSize = 12.5.sp)
                            }
                        }
                        if (ev != unbound.last()) HorizontalDivider(color = Line)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        // ===== 其他可能是电池（宽松识别，折叠观察兼容性）=====
        Row(
            Modifier.fillMaxWidth().clickable { suspectsExpanded = !suspectsExpanded }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(13.dp).background(Acc, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text("其他可能是电池", color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("${suspects.size} 台", color = Dim, fontSize = 12.5.sp)
            Spacer(Modifier.weight(1f))
            Text(if (suspectsExpanded) "▴ 收起" else "▾ 展开", color = Mut, fontSize = 12.5.sp)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedVisibility(visible = suspectsExpanded, enter = androidx.compose.animation.expandVertically(animationSpec = tween(220)), exit = androidx.compose.animation.shrinkVertically(animationSpec = tween(220))) {
            OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                    if (suspects.isEmpty()) {
                        Text("暂无疑似设备", color = Dim, fontSize = 13.5.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                    }
                    suspects.forEach { ev ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ev.rawName ?: "(无名)", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                                Text("${ev.mac} · ${ev.rssi}dBm", fontSize = 11.5.sp, color = Mut)
                            }
                        }
                        if (ev != suspects.last()) HorizontalDivider(color = Line)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // ===== 深度探测（GATT，手动触发；分层设计：基础=被动广播（默认），深度=主动连接（显式点击））=====
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(13.dp).background(Acc, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text("深度探测（GATT）", color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            InfoDot("平时 APP 只做基础扫描（被动听电池广播），不连接任何设备。仅当附近列表出现「仅编号广播」的电池（如租电/换电款），你点它那行的「探测」按钮，才会主动连接该电池：读取它公开的数据格，并向电池的指令口发送几组常见的只读查询指令（如读取基本信息），收到任何应答都会记进诊断日志。不发送设置/解锁/控制类指令，完成自动断开。用途：分析这类电池的电量藏在哪。")
            Spacer(Modifier.weight(1f))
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
            Text(
                phaseLabel,
                color = if (probeState.phase == GattProbeClient.Phase.FAILED) Warn else if (probeState.busy) Acc else Dim,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(4.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                // 常显提示：不点「探测」就只有基础功能，不会连接任何设备
                Text(
                    "默认只运行基础扫描（被动听广播），不连接任何设备。点列表里仅编号电池的「探测」才开始深度探测：读取公开数据 + 发送只读查询指令（无设置/解锁类指令），自动断开。",
                    color = Mut, fontSize = 11.5.sp, lineHeight = 15.sp,
                )
                if (probeState.phase != GattProbeClient.Phase.IDLE) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${probeState.mac ?: "--"} · ${probeState.detail}",
                        color = if (probeState.phase == GattProbeClient.Phase.FAILED) Warn else Acc,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (probeState.phase == GattProbeClient.Phase.DONE) {
                    Spacer(Modifier.height(4.dp))
                    Text("下一步：诊断日志 → 分享/导出发回，即可分析电量字段", color = Mut, fontSize = 11.5.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // ===== 桌面组件自动刷新(前台服务循环短扫描;v0.7.1 起默认关闭) =====
        var widgetInterval by remember { mutableStateOf(AppStore.bleWidgetIntervalSec) }
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.width(3.dp).height(13.dp).background(Acc, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text("桌面组件自动刷新", color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            // 长说明改问号点(大道至简):仅加桌面小组件的场景才需要开
            InfoDot("开启后后台服务定时扫描并刷新蓝牙桌面小组件，通知栏会常驻提示；熄屏期间系统限制扫描，组件保持旧值。不加桌面小组件建议保持关闭。")
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "关闭", 5 to "5秒", 30 to "30秒", 60 to "1分", 300 to "5分").forEach { (sec, label) ->
                val selected = widgetInterval == sec
                Text(
                    label,
                    fontSize = 13.sp,
                    color = if (selected) Acc else Mut,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (selected) Acc else Line, RoundedCornerShape(8.dp))
                        .padding(vertical = 7.dp)
                        .clickable {
                            widgetInterval = sec
                            AppStore.bleWidgetIntervalSec = sec
                            if (sec > 0) BleWidgetService.start(context) else BleWidgetService.stop(context)
                        },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        // ===== 诊断日志（默认收起，点击展开）=====
        Row(
            Modifier.fillMaxWidth().clickable { logExpanded = !logExpanded }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(13.dp).background(Acc, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text("诊断日志", color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(if (logExpanded) "▴ 收起" else "▾ 展开", color = Mut, fontSize = 12.5.sp)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedVisibility(visible = logExpanded, enter = androidx.compose.animation.expandVertically(animationSpec = tween(220)), exit = androidx.compose.animation.shrinkVertically(animationSpec = tween(220))) {
            OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 12.dp)) {
                    // v0.7.1 整改:说明日志内容与用法,导出前先看「扫描已停止」汇总行
                    Text("全量记录周边广播（含厂商数据 / 原始载荷），可导出离线分析；「扫描已停止」行有本次汇总", color = Mut, fontSize = 11.5.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                    // v0.7.1 二轮反馈:按钮两字防换行 + 紧凑内边距,三按钮必单行
                    OutlinedButton(
                        onClick = {
                            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                            exportLauncher.launch("ble_battery_log_$ts.txt")
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("导出", fontSize = 13.sp) }
                    Spacer(Modifier.width(8.dp))
                    // 一键分享:系统分享面板直发微信/QQ 传电脑(替代来回拷文件)
                    OutlinedButton(
                        onClick = {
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
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("分享", fontSize = 13.sp) }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            BatteryBleLog.clear()
                            message = "日志已清空"
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("清空", fontSize = 13.sp) }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    // 筛选弹窗（右上角入口）
    if (showFilterDialog) {
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text("按电量筛选未绑定") },
            text = {
                Column {
                    Text(
                        "看到某块电池当前电量时输入（如 79），列表只显示匹配的；几分钟后电量变了再换新数字，两轮都命中的就是你的电池。",
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = Mut,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = socFilterText,
                        onValueChange = { socFilterText = it.filter(Char::isDigit).take(3).let { t -> t.toIntOrNull()?.let { v -> if (v > 100) "100" else t } ?: t } },
                        label = { Text("电量 0-100（留空显示全部）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showFilterDialog = false }) { Text("确定") } },
            dismissButton = {
                TextButton(onClick = { socFilterText = ""; showFilterDialog = false }) { Text("清除") }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String, info: String? = null) {
    // v0.7.1 分块强化:主题色竖条 + 提亮标题,块与块视觉分离
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(13.dp).background(Acc, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        if (info != null) {
            Spacer(Modifier.width(6.dp))
            InfoDot(info)
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** 问号说明点：点击弹出悬浮说明层（Popup 浮层，不撑开页面布局）。 */
@Composable
private fun InfoDot(text: String) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "?",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (open) Acc else Mut,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .size(16.dp)
                .background(if (open) Acc.copy(alpha = 0.15f) else Line, CircleShape)
                .clickable { open = !open }
                .wrapContentSize(Alignment.Center),
        )
        // DropdownMenu:悬浮在 ? 下方且不撑布局;官方组件已处理"点外部关闭"的时序(直用 Popup+focusable 有当帧竞态闪退)
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(272.dp),
        ) {
            Text(
                text,
                color = Txt,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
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
