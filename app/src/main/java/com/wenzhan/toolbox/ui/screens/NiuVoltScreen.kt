package com.wenzhan.toolbox.ui.screens

import android.Manifest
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.outlined.ElectricBike
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wenzhan.toolbox.core.niu.BleConnState
import com.wenzhan.toolbox.core.niu.BleDevice
import com.wenzhan.toolbox.core.niu.BleEvent
import com.wenzhan.toolbox.core.niu.CapacityLevel
import com.wenzhan.toolbox.core.niu.CurrentCode
import com.wenzhan.toolbox.core.niu.ExtraCommand
import com.wenzhan.toolbox.core.niu.HexCodec
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.core.niu.NiuDeviceFilter
import com.wenzhan.toolbox.core.niu.NiuFrameParser
import com.wenzhan.toolbox.core.niu.NiuFrames
import com.wenzhan.toolbox.core.niu.NiuProtocolFamily
import com.wenzhan.toolbox.core.niu.RealBleClient
import com.wenzhan.toolbox.core.niu.VoltageLevel
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzChip
import com.wenzhan.toolbox.ui.components.WzDialog
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzIconBtn
import com.wenzhan.toolbox.ui.components.WzLink
import com.wenzhan.toolbox.ui.components.WzOptionRow
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzSwitch
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.components.WzWarnBox
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccInk
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Surface2
import com.wenzhan.toolbox.ui.theme.Surface3
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class FrameLog(val time: String, val sent: Boolean, val text: String, val hex: String?)

private val TIME_FMT = SimpleDateFormat("HH:mm:ss", Locale.CHINA)

/** 电压档确认弹窗警告：安全红线 + 档位不匹配的真实表现（用户真车实测 2026-10）。 */
private const val VOLTAGE_MISMATCH_WARNING =
    "电池实际电压必须与目标档位一致，不匹配不会立刻损坏车辆，但仪表会异常：\n" +
        "· 实际电池比档位高（如 72V 电池切 60V 档）→ 车机可能提示错误/警告代码 11；\n" +
        "· 实际电池比档位低（如 60V 电池切 72V 档）→ 仪表可能显示电压过低、电量进度条为零，" +
        "继续大电流骑行有烧毁控制器风险。\n" +
        "请在车辆静止、电门开启(便于观察仪表)、不拧油门时操作；调错档位改回正确档位即可恢复。"

/** 待确认的发送动作(调压/其他功能/容量共用一个确认弹窗)。 */
private class PendingSend(
    val title: String,
    val protocol: String,
    val warning: String,
    val frame: () -> ByteArray,
    val voltage: VoltageLevel? = null,
)

/** 必读弹窗每个应用进程只自动弹一次;之后点顶栏"必读"随时可看。 */
private var manualShownThisSession = false

/**
 * 小牛调压（原型 scr-niu 4 步向导 + scr-niu-tools 工程模式）：
 * ① 连接车辆(含连接测试) → ② 方案/容量 → ③ 电压 → ④ 确认；顶栏「工程」进入其他功能/日志/开发者模式。
 */
@Composable
fun NiuVoltScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // ---- 模式:仅真实模式(真机车机) ----
    var btGranted by remember { mutableStateOf(false) }

    val client = remember { RealBleClient(context.applicationContext) }
    val connState by client.state.collectAsState()
    var scanning by remember { mutableStateOf(false) }
    val devices = remember { mutableStateListOf<BleDevice>() }
    val logs = remember { mutableStateListOf<FrameLog>() }
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<PendingSend?>(null) }
    // 发送成功后的等待期：车机约 5~10 秒才显示调压结果，避免用户以为失败
    var awaitingCar by remember { mutableStateOf(false) } // 发送后等待车机响应(固定 5 秒)
    var waitRemain by remember { mutableIntStateOf(5) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var hadReady by remember { mutableStateOf(false) } // 本连接是否曾就绪（区分连接失败与中途断开）

    // ---- 方案:一(485,主流) / 二(串口,一线通) ----
    var scheme485 by remember { mutableStateOf(true) } // 默认方案一(485),无效再换方案二
    var currentCode by remember { mutableStateOf(CurrentCode.A26) }
    var selectedVoltage by remember { mutableStateOf<VoltageLevel?>(null) }
    val family: NiuProtocolFamily = if (scheme485) NiuProtocolFamily.RS485 else NiuProtocolFamily.UART_SINGLE_WIRE

    // ---- 连接测试(成对 25 码指令,自动恢复) ----
    var connTestRunning by remember { mutableStateOf(false) }
    var connTestResult by remember { mutableStateOf("") }

    // ---- 向导 / 工程模式 ----
    var step by remember { mutableIntStateOf(1) } // 1 连接 2 方案 3 电压 4 确认
    var showTools by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(true) }
    val filterKeyword = remember { mutableStateOf("NIU") }
    var customHex by remember { mutableStateOf("") }
    var customMsg by remember { mutableStateOf("") }
    var repeatCount by remember { mutableStateOf("1") }
    var repeatInterval by remember { mutableStateOf("300") }
    var showManual by remember { mutableStateOf(!manualShownThisSession) }

    // 权限申请/授权后重扫的桥接(声明在前,赋值在各函数/launcher 之后)
    var launchPermRequest: (() -> Unit)? = null
    var autoRescan: (() -> Unit)? = null

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.BLUETOOTH_SCAN] == true &&
            grants[Manifest.permission.BLUETOOTH_CONNECT] == true
        btGranted = ok
        if (ok) {
            NiuBleLog.i("PERMISSION", "蓝牙权限已授予")
            autoRescan?.invoke()
        } else {
            NiuBleLog.e("PERMISSION", "用户拒绝蓝牙权限,真实模式无法扫描/连接")
            message = "需要「附近的设备」权限才能扫描车机,请在系统设置中允许"
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.openOutputStream(u)?.use { os ->
                    val header = "小牛调压 BLE 诊断日志\n" +
                        "app=v${com.wenzhan.toolbox.BuildConfig.VERSION_NAME}(${com.wenzhan.toolbox.BuildConfig.VERSION_CODE}) " +
                        "mode=real\n" +
                        "device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} " +
                        "android=${android.os.Build.VERSION.RELEASE} sdk=${android.os.Build.VERSION.SDK_INT}\n" +
                        "导出时间=${TIME_FMT.format(Date())}\n" +
                        "----------------------------------------\n"
                    os.write(NiuBleLog.exportText(header).toByteArray(Charsets.UTF_8))
                }
                NiuBleLog.i("UI_EXPORT", "日志已导出")
                message = "诊断日志已导出"
            }
        }
    }

    fun ensureBtPermission(): Boolean {
        val scanOk = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val connOk = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (scanOk && connOk) {
            btGranted = true
            return true
        }
        NiuBleLog.w("PERMISSION", "缺少蓝牙权限,发起运行时申请")
        launchPermRequest?.invoke()
        return false
    }

    fun addLog(sent: Boolean, text: String, hex: String? = null) {
        logs.add(0, FrameLog(TIME_FMT.format(Date()), sent, text, hex))
        if (logs.size > 100) logs.removeAt(logs.lastIndex)
    }

    fun startScan() {
        if (scanJob?.isActive == true) return
        if (!ensureBtPermission()) {
            scanning = false
            return
        }
        scanning = true
        devices.clear()
        scanJob = scope.launch {
            try {
                // 过滤词:留空=显示全部设备手动选;"NIU"=智能识别;其他=按包含匹配
                client.scan(null).collect { d ->
                    val kw = filterKeyword.value.trim()
                    val show = when {
                        kw.isEmpty() -> true
                        kw.equals("NIU", ignoreCase = true) -> NiuDeviceFilter.isNiuVehicle(d.name)
                        else -> d.name?.contains(kw, ignoreCase = true) == true
                    }
                    if (show && devices.none { it.address == d.address }) devices.add(d)
                }
            } finally {
                // 扫描流结束(蓝牙关闭/失败/被取消)时收敛状态,避免"停止扫描"卡住
                scanning = false
                scanJob = null
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        scanning = false
    }

    fun connect(d: BleDevice) {
        scope.launch {
            NiuBleLog.i("UI_CONNECT", "用户点击连接 ${d.name}")
            message = "连接中…"
            val ok = client.connect(d)
            // 失败原因优先用客户端事件给出的具体信息(如"连到的是音箱/其他设备")
            if (ok) {
                message = "已连接 ${d.name},服务就绪"
            } else if (message == "连接中…" || message.isEmpty()) {
                message = "连接失败"
            }
        }
    }

    fun sendFrame(frame: ByteArray, waitForCar: Boolean = false): Boolean {
        // 等待车机响应期间禁止任何重复/并发发送（含双击确认、工程模式按钮）
        if (awaitingCar) {
            message = "等待车机响应中，请稍候再发送"
            return false
        }
        if (waitForCar) {
            awaitingCar = true
            waitRemain = 5
        }
        scope.launch {
            try {
                message = ""
                // 重发:次数/间隔可调(教程"不行就多重复操作几次")
                val times = repeatCount.toIntOrNull()?.coerceIn(1, 20) ?: 1
                val gap = repeatInterval.toLongOrNull()?.coerceIn(0, 5000) ?: 300L
                NiuBleLog.i(
                    "UI_SEND",
                    "发起发送 ${NiuFrameParser.describe(frame)} 次数=$times 间隔=${gap}ms " +
                        "scheme=${if (scheme485) "方案一(485)" else "方案二(串口)"} family=$family",
                )
                repeat(times) { i ->
                    if (i > 0) delay(gap)
                    addLog(
                        sent = true,
                        text = NiuFrameParser.describe(frame) + if (times > 1) " (${i + 1}/$times)" else "",
                        hex = HexCodec.toHex(frame),
                    )
                    val r = client.write(frame)
                    if (r.isFailure) {
                        message = "发送失败:${r.exceptionOrNull()?.message}"
                        return@launch
                    }
                }
                if (!waitForCar) {
                    // 部分车机(如 NX风速)从不回包,写入成功即完成;提示用户以车辆实际反应为准
                    message = "已发送"
                    return@launch
                }
                // 电压档:固定 5 秒等待期(车机约 5~10 秒才更新仪表),避免"点了没反应"的错觉
                message = "等待车机响应…"
                for (i in 5 downTo 1) {
                    if (client.state.value == BleConnState.DISCONNECTED) {
                        message = "连接已断开，请重新连接"
                        return@launch
                    }
                    waitRemain = i
                    delay(1000)
                }
                message = "完成"
            } finally {
                if (waitForCar) awaitingCar = false
            }
        }
        return true
    }

    /** 连接测试:发一对可逆的仪表 25 码指令(解除→恢复),验证写入链路且不影响骑行。 */
    fun runConnectionTest() {
        scope.launch {
            connTestRunning = true
            connTestResult = "测试中…"
            NiuBleLog.i("CONN_TEST", "开始连接测试(解除/恢复仪表25码成对发送,自动恢复原状)")
            val steps = listOf(
                ExtraCommand.DASH_25_REMOVE to "解除仪表25码",
                ExtraCommand.DASH_25_RESTORE to "恢复仪表25码",
            )
            var allOk = true
            var failMsg = ""
            for ((cmd, name) in steps) {
                val frame = NiuFrames.buildExtra(cmd)
                val r = client.write(frame)
                if (r.isFailure) {
                    failMsg = "$name 发送失败:${r.exceptionOrNull()?.message}"
                    NiuBleLog.e("CONN_TEST", "$name 写入失败")
                    allOk = false
                    break
                }
                addLog(sent = true, text = "连接测试·$name", hex = HexCodec.toHex(frame))
                delay(150)
            }
            connTestResult = if (allOk) "成功" else "失败：$failMsg"
            NiuBleLog.i("CONN_TEST", if (allOk) "测试通过(写入成功)" else "测试未通过:$failMsg")
            connTestRunning = false
        }
    }

    // 桥接赋值(必须在各函数/launcher 声明之后)
    launchPermRequest = {
        permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
    }
    autoRescan = { startScan() }

    // 收集连接状态/事件:错误原因/被动断开要在页面上可见
    LaunchedEffect(Unit) {
        launch {
            client.state.collect { st ->
                if (st == BleConnState.SERVICE_DISCOVERED) hadReady = true
            }
        }
        client.events.collect { e ->
            when (e) {
                is BleEvent.Error -> message = e.message
                BleEvent.Disconnected -> {
                    // 仅对本会话真正就绪过的连接提示断开并退回第 1 步，避免覆盖连接失败的具体原因
                    if (hadReady) {
                        message = "已断开连接"
                        connTestResult = ""
                        if (step > 1) step = 1
                        hadReady = false
                    }
                }
            }
        }
    }

    // 必读弹窗每进程只自动弹一次：展示即记位，避免未关闭就离开页面导致下次重复弹出
    LaunchedEffect(Unit) {
        if (showManual) manualShownThisSession = true
    }

    // 过滤词变化时清空设备列表,按新词重新筛选
    LaunchedEffect(filterKeyword.value) {
        devices.clear()
    }

    // 离开页面:停止扫描并断开(真机接入后这里是释放 GATT 句柄的关键路径)
    DisposableEffect(Unit) {
        NiuBleLog.i("PAGE_OPEN", "进入小牛调压页")
        // 权限申请统一由下方 LaunchedEffect 的 startScan() 发起，避免两处同时 launch 权限弹窗
        onDispose {
            scanJob?.cancel()
            NiuBleLog.i("PAGE_CLOSE", "离开/切换模式,自动断开并停止扫描")
            val c = client
            CoroutineScope(Dispatchers.Default).launch { c.disconnect() }
        }
    }

    // 扫描/回包收集:进入页面自动开始
    LaunchedEffect(Unit) {
        message = ""
        devices.clear()
        scanning = false
        startScan()
        client.incoming.collect { ack ->
            val hex = HexCodec.toHex(ack)
            addLog(sent = false, text = hex, hex = hex)
        }
    }

    val connected = connState == BleConnState.SERVICE_DISCOVERED
    val connLabel = when (connState) {
        BleConnState.SERVICE_DISCOVERED -> "服务就绪"
        BleConnState.CONNECTED -> "已连接"
        BleConnState.CONNECTING, BleConnState.DISCONNECTING -> "切换中"
        BleConnState.DISCONNECTED -> "未连接"
    }
    val connTone = when (connState) {
        BleConnState.SERVICE_DISCOVERED -> WzTone.Acc
        BleConnState.CONNECTED, BleConnState.CONNECTING, BleConnState.DISCONNECTING -> WzTone.Warn
        BleConnState.DISCONNECTED -> WzTone.Mute
    }
    val stepText = when (step) {
        1 -> "连接…"
        2 -> "选方案"
        3 -> "选电压"
        else -> "确认"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (!showTools) {
            WzAppBar(
                title = "小牛调压",
                subtitle = "第 $step 步 / 共 4 步 · $stepText",
                onBack = onBack,
                actions = {
                    WzPill(connLabel, tone = connTone)
                    WzBtn("必读", onClick = { showManual = true }, small = true, kind = WzBtnKind.Line)
                    WzIconBtn(Icons.Filled.Build, onClick = { showTools = true }, contentDescription = "工程模式")
                },
            )
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
                // ===== 4 步步骤条 =====
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("① 连接车机", "② 选择方案", "③ 选择电压", "④ 确认").forEachIndexed { i, label ->
                        val idx = i + 1
                        val on = step == idx
                        val done = step > idx
                        Column(Modifier.weight(1f)) {
                            Box(
                                Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                                    .background(if (done || on) Acc.copy(alpha = if (on) 0.55f else 1f) else Surface3),
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                color = if (on) Acc else if (done) Txt else Dim,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                if (step == 1) {
                    // ================= ① 连接车机 =================
                    WzSecTitle("选择要连接的车机", trailing = if (scanning) "扫描中" else null)
                    Spacer(Modifier.height(8.dp))
                    if (devices.isEmpty()) {
                        WzCard(flat = true, tight = true) {
                            Text(
                                if (scanning) "正在搜索小牛车机蓝牙(NIU Link / NIU Link+)…" else "扫描已停止，点下方「重新扫描」",
                                fontSize = 12.sp, color = Mut,
                            )
                        }
                    }
                    devices.forEach { d ->
                        WzCard(tight = true, padding = 11.dp, modifier = Modifier.padding(bottom = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).background(AccSoft, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.ElectricBike, null, tint = Acc, modifier = Modifier.size(19.dp))
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(d.name ?: "(无名)", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt, maxLines = 1)
                                    Text("${d.address} · ${d.rssi} dBm", fontSize = 10.5.sp, color = Mut, fontFamily = Mono, maxLines = 1)
                                }
                                WzBtn(
                                    "连接", small = true,
                                    enabled = connState == BleConnState.DISCONNECTED,
                                    onClick = { stopScan(); connect(d) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("先在小牛官方 APP 断开车机蓝牙", fontSize = 11.5.sp, color = Mut, modifier = Modifier.weight(1f))
                        WzLink(if (scanning) "停止扫描" else "重新扫描", onClick = { if (scanning) stopScan() else startScan() })
                    }
                    if (message.isNotEmpty()) {
                        Text(message, fontSize = 12.sp, color = Warn, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (connected) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WzBtn(if (connTestRunning) "测试中…" else "连接测试", onClick = { runConnectionTest() }, enabled = !connTestRunning, small = true, kind = WzBtnKind.Line)
                            Text(
                                connTestResult.ifEmpty { "可逆 · 不影响骑行" },
                                fontSize = 11.5.sp,
                                color = when {
                                    connTestResult.startsWith("✓") -> Acc
                                    connTestResult.startsWith("✗") -> Bad
                                    else -> Dim
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    WzWarnBox("车辆静止 · 不拧油门 · 电压档与电池一致")
                    Spacer(Modifier.height(12.dp))
                    WzBtn(
                        if (connected) "下一步：选择方案" else "① 请先连接车辆",
                        block = true, enabled = connected,
                        onClick = { step = 2; message = "" },
                    )
                }

                if (step >= 2) {
                    // 已连接摘要条
                    WzCard(flat = true, tight = true, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (connected) "已连接车机 · $connLabel" else "未连接车机",
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = if (connected) Acc else Warn, modifier = Modifier.weight(1f),
                            )
                            if (connected) {
                                WzBtn("断开", onClick = { scope.launch { client.disconnect() } }, small = true, kind = WzBtnKind.Ghost)
                                Spacer(Modifier.width(6.dp))
                            }
                            WzLink("更换 ›", onClick = { step = 1 })
                        }
                    }
                    // 发送失败/等待结束/断连等反馈在步骤 2~4 也要可见
                    if (message.isNotEmpty()) {
                        Text(message, fontSize = 12.sp, color = Warn, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (step == 2) {
                    // ================= ② 选择方案 / 容量 =================
                    WzCard(padding = 14.dp) {
                        Text("② 选择方案", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(10.dp))
                        WzOptionRow(title = "方案 1（推荐）", sub = "485 配置协议", selected = scheme485, onClick = { scheme485 = true })
                        Spacer(Modifier.height(8.dp))
                        WzOptionRow(title = "方案 2", sub = "串口（一线通）协议", selected = !scheme485, onClick = { scheme485 = false })
                        if (family == NiuProtocolFamily.RS485) {
                            Spacer(Modifier.height(14.dp))
                            Text("选择电池容量", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                            Text("与实际电池一致（铅酸参考）", fontSize = 11.5.sp, color = Dim, modifier = Modifier.padding(top = 4.dp))
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CurrentCode.entries.forEach { cc ->
                                    WzChip(
                                        "${cc.ah}Ah", selected = cc == currentCode,
                                        modifier = Modifier.weight(1f),
                                        onClick = { currentCode = cc },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        WzBtn(
                            if (connected) "下一步：选择电压" else "① 请先连接车辆",
                            block = true,
                            enabled = connected && !connTestRunning && !awaitingCar,
                            onClick = { step = 3 },
                        )
                    }
                }

                if (step == 3) {
                    // ================= ③ 选择电压 =================
                    WzCard(padding = 14.dp) {
                        Text("③ 选择电压", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            VoltageLevel.entries.forEach { lv ->
                                val selected = selectedVoltage == lv
                                Column(
                                    Modifier
                                        .weight(1f).height(84.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (selected) Acc else Surface2)
                                        .clickable(enabled = !connTestRunning && !awaitingCar) { selectedVoltage = lv },
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        "${lv.volts}", fontSize = 29.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                                        fontFamily = Mono, color = if (selected) AccInk else Txt,
                                    )
                                    Text(
                                        if (selected) "已选择" else "V 档",
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                        color = if (selected) AccInk.copy(alpha = 0.85f) else Mut,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        WzBtn(
                            when {
                                !connected -> "① 请先连接车辆"
                                selectedVoltage == null -> "③ 请先选择电压"
                                else -> "下一步：确认调压 · ${selectedVoltage?.volts}V"
                            },
                            block = true,
                            enabled = connected && selectedVoltage != null && !connTestRunning && !awaitingCar,
                            onClick = { step = 4 },
                        )
                    }
                }

                if (awaitingCar) {
                    Spacer(Modifier.height(10.dp))
                    WzCard(tight = true, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Acc)
                            Spacer(Modifier.width(8.dp))
                            Text("指令已写入，等待车机响应… ${waitRemain}s", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Acc)
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Surface2)) {
                            Box(Modifier.fillMaxWidth((5 - waitRemain) / 5f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Acc))
                        }
                        Text("约 5~10 秒后仪表更新", fontSize = 11.5.sp, color = Dim, modifier = Modifier.padding(top = 6.dp))
                    }
                }

                if (step == 4) {
                    // ================= ④ 确认 =================
                    Spacer(Modifier.height(10.dp))
                    WzCard(padding = 14.dp) {
                        Text("④ 确认调压", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("协议方案", fontSize = 12.5.sp, color = Mut)
                            Text(
                                if (family == NiuProtocolFamily.RS485) "485 · ${selectedVoltage?.volts ?: "--"}V / ${currentCode.ah}Ah" else family.label,
                                fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Txt,
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("目标电压", fontSize = 12.5.sp, color = Mut)
                            Text(selectedVoltage?.let { "${it.volts} V" } ?: "未选择", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Acc, fontFamily = Mono)
                        }
                        Spacer(Modifier.height(8.dp))
                        WzWarnBox("电压须与电池一致 · 发送后等 5 秒")
                        Spacer(Modifier.height(10.dp))
                        WzBtn(
                            when {
                                !connected -> "① 请先连接车辆"
                                selectedVoltage == null -> "③ 请先选择电压"
                                else -> "确定调压 · ${selectedVoltage?.volts}V"
                            },
                            block = true,
                            enabled = connected && selectedVoltage != null && !connTestRunning && !awaitingCar,
                            onClick = {
                                val lv = selectedVoltage ?: return@WzBtn
                                pending = PendingSend(
                                    title = "切换额定电压为 ${lv.volts}V?",
                                    protocol = if (family == NiuProtocolFamily.RS485) "485 · ${lv.volts}V / ${currentCode.ah}Ah" else family.label,
                                    warning = "电压须与电池一致 · 发送后等 5 秒",
                                    frame = {
                                        if (family == NiuProtocolFamily.RS485) {
                                            NiuFrames.buildConfig485(lv, currentCode)
                                        } else {
                                            NiuFrames.buildSetVoltage(family, lv)
                                        }
                                    },
                                    voltage = lv,
                                )
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            WzLink("上一步：修改电压", onClick = { step = 3 })
                        }
                    }
                }
            }
        } else {
            // ================= 工程模式（原型 scr-niu-tools）=================
            WzAppBar(
                title = "车机工具箱", subtitle = "工程模式 · 连接后可用", onBack = { showTools = false },
                actions = { WzPill(if (connected) "服务就绪" else "未连接", tone = if (connected) WzTone.Acc else WzTone.Mute) },
            )
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
                if (message.isNotEmpty()) {
                    Text(message, fontSize = 12.sp, color = Warn, modifier = Modifier.padding(bottom = 8.dp))
                }
                // ===== 其他功能指令 =====
                WzCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("其他功能指令", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
                        Text("成对可恢复", fontSize = 11.5.sp, color = Dim)
                    }
                    Text("串口 · 限速 / 仪表 / 报警", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 3.dp, bottom = 8.dp))
                    ExtraCommand.entries.chunked(2).forEach { rowCmds ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            rowCmds.forEach { cmd ->
                                WzBtn(
                                    cmd.label, small = true, kind = WzBtnKind.Line,
                                    modifier = Modifier.weight(1f),
                                    enabled = connected,
                                    onClick = {
                                        pending = PendingSend(
                                            title = "发送「${cmd.label}」?",
                                            protocol = "串口",
                                            warning = "成对可恢复 · 遵守当地法规",
                                            frame = { NiuFrames.buildExtra(cmd) },
                                        )
                                    },
                                )
                            }
                            if (rowCmds.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text("485 · 容量配置", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        CapacityLevel.entries.forEach { cap ->
                            WzBtn(
                                "配置 ${cap.label}", small = true, kind = WzBtnKind.Line,
                                modifier = Modifier.weight(1f),
                                enabled = connected,
                                onClick = {
                                    pending = PendingSend(
                                        title = "配置容量为 ${cap.label}?",
                                        protocol = "485",
                                        warning = "请与实际电池容量一致。",
                                        frame = { NiuFrames.buildCapacity(cap) },
                                    )
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                // ===== 收发日志 =====
                WzCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("收发日志", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WzBtn("导出", small = true, kind = WzBtnKind.Line, onClick = {
                                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                                exportLauncher.launch("niu_ble_log_$ts.txt")
                            })
                            WzBtn("清空", small = true, kind = WzBtnKind.Line, onClick = {
                                logs.clear()
                                NiuBleLog.clear()
                                NiuBleLog.i("UI_CLEAR", "用户清空日志")
                            })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (logs.isEmpty()) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).padding(10.dp)) {
                            Text("暂无记录", fontSize = 11.5.sp, color = Dim)
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).padding(horizontal = 11.dp, vertical = 6.dp)) {
                            logs.take(6).forEachIndexed { i, log ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        log.hex?.let { customHex = it; customMsg = "已回填:${log.text}" }
                                    }.padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(if (log.sent) "↑" else "↓", fontSize = 11.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = if (log.sent) Acc else Warn)
                                    Spacer(Modifier.width(5.dp))
                                    Text(log.time, fontSize = 10.5.sp, fontFamily = Mono, color = Dim)
                                    Spacer(Modifier.width(6.dp))
                                    Text(log.text, fontSize = 10.5.sp, fontFamily = Mono, color = Txt, maxLines = 1, modifier = Modifier.weight(1f))
                                }
                                if (i < minOf(logs.size, 6) - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                // ===== 开发者模式 =====
                WzCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("开发者模式", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                            Text("识别/发送失败时的手动兜底；稳定后可关闭", fontSize = 11.5.sp, color = Dim, modifier = Modifier.padding(top = 2.dp))
                        }
                        WzSwitch(checked = advanced, onChange = { advanced = it })
                    }
                    if (advanced) {
                        Spacer(Modifier.height(10.dp))
                        Text("扫描过滤", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Mut)
                        Spacer(Modifier.height(4.dp))
                        WzField(value = filterKeyword.value, onValueChange = { filterKeyword.value = it }, placeholder = "留空=全部设备；NIU=智能识别", mono = true)
                        Text("改完回第①步点「重新扫描」生效", fontSize = 11.5.sp, color = Dim, modifier = Modifier.padding(top = 4.dp))

                        Spacer(Modifier.height(10.dp))
                        Text("自定义 HEX 发送（支持空格/冒号，奇数位自动补 0）", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Mut)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WzField(
                                value = customHex,
                                onValueChange = { customHex = it; customMsg = "" },
                                placeholder = "如 67 84 85 59 …", mono = true,
                                modifier = Modifier.weight(1f),
                            )
                            WzBtn(
                                "发送", kind = WzBtnKind.Line,
                                enabled = connected && customHex.isNotBlank() && !connTestRunning,
                                onClick = {
                                    try {
                                        val frame = HexCodec.fromHex(customHex)
                                        customMsg = if (sendFrame(frame)) "已发送" else ""
                                    } catch (e: Exception) {
                                        customMsg = "格式错误:${e.message}"
                                    }
                                },
                            )
                        }
                        if (customMsg.isNotEmpty()) {
                            Text(customMsg, fontSize = 11.5.sp, color = Warn, modifier = Modifier.padding(top = 4.dp))
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("重发设置（一键指令与自定义发送共用）", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Mut)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WzField(value = repeatCount, onValueChange = { repeatCount = it }, placeholder = "次数", mono = true, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                            WzField(value = repeatInterval, onValueChange = { repeatInterval = it }, placeholder = "间隔", mono = true, unit = "ms", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                        }
                        Text(
                            "改字节技巧：先从其他功能/电压按钮发一条，再点日志条目回填原始帧，修改字节后发送。",
                            fontSize = 11.5.sp, color = Dim, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }

    // 发送确认弹窗
    pending?.let { p ->
        WzDialog(
            title = p.title,
            body = "协议：${p.protocol}\n⚠ ${p.warning}",
            confirmText = "确认发送",
            onConfirm = {
                val action = p
                pending = null
                // 仅电压档指令才同步选中电压，避免工程模式的其他指令把已选电压清空
                if (action.voltage != null) selectedVoltage = action.voltage
                sendFrame(action.frame(), waitForCar = action.voltage != null)
            },
            dismissText = "取消",
            onDismiss = { pending = null },
        )
    }

    // 必读弹窗:每进程首次进入自动弹出,之后点顶栏"必读"随时查看
    if (showManual) {
        androidx.compose.ui.window.Dialog(onDismissRequest = {
            showManual = false
            manualShownThisSession = true
        }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(com.wenzhan.toolbox.ui.theme.CardBg).padding(16.dp),
            ) {
                Text("小牛调压 · 必读", fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "【操作步骤】\n" +
                            "1. 先在小牛官方 APP 断开车机蓝牙(必做,否则连不上);\n" +
                            "2. 回到本页,等扫描出你的车机(NIU Link / NIU Link+),点连接;\n" +
                            "3. 点「连接测试」确认双向通信正常;\n" +
                            "4. 按向导选方案与电压档，确认发送。\n\n" +
                            "【安全警告】\n" +
                            "· 电池实际电压必须与目标档位一致，不匹配时仪表会异常：" +
                            "72V 电池切 60V 档可能报错误/警告代码 11；60V 电池切 72V 档可能显示电压过低、电量条为零；\n" +
                            "· 车辆静止、电门开启(便于观察仪表)、全程不拧油门；调错档位改回正确档位即可恢复；\n" +
                            "· 解除限速可能违反当地法规，请仅在合规场地使用。\n\n" +
                            "【免责声明】\n" +
                            "本工具仅供个人学习研究,改装需自担风险并遵守当地法规;" +
                            "切档前务必确认电池实际电压与档位一致(不匹配会报代码 11 或显示电压过低/电量条为零)," +
                            "继续大电流骑行可能烧毁控制器。",
                        fontSize = 12.5.sp, lineHeight = 19.sp, color = Mut,
                    )
                }
                Spacer(Modifier.height(14.dp))
                WzBtn("我已阅读", block = true, onClick = { showManual = false; manualShownThisSession = true })
            }
        }
    }
}
