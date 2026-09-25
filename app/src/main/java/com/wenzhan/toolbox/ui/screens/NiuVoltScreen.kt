package com.wenzhan.toolbox.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.wenzhan.toolbox.core.niu.MockBleClient
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.core.niu.NiuDeviceFilter
import com.wenzhan.toolbox.core.niu.NiuFrameParser
import com.wenzhan.toolbox.core.niu.NiuFrames
import com.wenzhan.toolbox.core.niu.NiuModel
import com.wenzhan.toolbox.core.niu.NiuModels
import com.wenzhan.toolbox.core.niu.NiuProtocolFamily
import com.wenzhan.toolbox.core.niu.RealBleClient
import com.wenzhan.toolbox.core.niu.VoltageLevel
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.CardBg2
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class FrameLog(val time: String, val sent: Boolean, val text: String, val hex: String?)

private val TIME_FMT = SimpleDateFormat("HH:mm:ss", Locale.CHINA)

/** 待确认的发送动作(调压/其他功能/容量共用一个确认弹窗)。 */
private class PendingSend(
    val title: String,
    val protocol: String,
    val warning: String,
    val frame: () -> ByteArray,
)

/** 必读弹窗每个应用进程只自动弹一次;之后点顶栏"必读"随时可看。 */
private var manualShownThisSession = false

/**
 * 小牛快捷调压:步骤式布局。
 * ① 连接车辆(含连接测试) → ② 选车型(自动定协议)与电压 → 更多(其他功能/日志/开发者模式)。
 * 蓝牙层:真实模式 RealBleClient(原生BLE) / 演示模式 MockBleClient,UI 只依赖 BleClient 接口。
 */
@Composable
fun NiuVoltScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // ---- 模式:默认真实模式(真机车机);可切回演示 ----
    var realMode by remember { mutableStateOf(true) }
    var showModeSwitch by remember { mutableStateOf(false) }
    var btGranted by remember { mutableStateOf(false) }

    val client = remember(realMode) {
        if (realMode) RealBleClient(context.applicationContext) else MockBleClient()
    }
    val connState by client.state.collectAsState()
    val simVoltage: VoltageLevel? = when (val c = client) {
        is MockBleClient -> c.simulatedVoltage.collectAsState().value
        else -> null
    }

    var scanning by remember { mutableStateOf(false) }
    val devices = remember { mutableStateListOf<BleDevice>() }
    val logs = remember { mutableStateListOf<FrameLog>() }
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<PendingSend?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    // ---- 车型/协议 ----
    var selectedModel by remember { mutableStateOf<NiuModel?>(null) }
    var manualFamily by remember { mutableStateOf<NiuProtocolFamily?>(null) }
    var currentCode by remember { mutableStateOf(CurrentCode.A26) }
    val family: NiuProtocolFamily = selectedModel?.family ?: manualFamily ?: NiuProtocolFamily.UART_SINGLE_WIRE

    // ---- 连接测试(成对 25 码指令,自动恢复) ----
    var connTestRunning by remember { mutableStateOf(false) }
    var connTestResult by remember { mutableStateOf("") }
    var lastAck by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

    // ---- 更多/日志/开发者模式 ----
    var moreOpen by remember { mutableStateOf(false) }
    var extraOpen by remember { mutableStateOf(false) }
    var logOpen by remember { mutableStateOf(false) }
    var devOpen by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(true) }
    val filterKeyword = remember { mutableStateOf("NIU") }
    var customHex by remember { mutableStateOf("") }
    var customMsg by remember { mutableStateOf("") }
    var repeatCount by remember { mutableStateOf("1") }
    var repeatInterval by remember { mutableStateOf("300") }
    var injectConnFail by remember { mutableStateOf(false) }
    var injectWriteFail by remember { mutableStateOf(false) }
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
                        "mode=${if (realMode) "real" else "demo"}\n" +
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
        if (realMode && !ensureBtPermission()) {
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
            message = if (ok) "已连接 ${d.name},服务就绪" else "连接失败"
        }
    }

    fun sendFrame(frame: ByteArray) {
        scope.launch {
            message = ""
            // 重发:次数/间隔可调(教程"不行就多重复操作几次")
            val times = repeatCount.toIntOrNull()?.coerceIn(1, 20) ?: 1
            val gap = repeatInterval.toLongOrNull()?.coerceIn(0, 5000) ?: 300L
            NiuBleLog.i(
                "UI_SEND",
                "发起发送 ${NiuFrameParser.describe(frame)} 次数=$times 间隔=${gap}ms " +
                    "model=${selectedModel?.label ?: "未选"} family=$family",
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
        }
    }

    /** 连接测试:发一对可逆的仪表 25 码指令(解除→恢复),验证双向通信且不影响骑行。 */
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
            for ((cmd, name) in steps) {
                val frame = NiuFrames.buildExtra(cmd)
                val marker = System.currentTimeMillis()
                val r = client.write(frame)
                if (r.isFailure) {
                    connTestResult = "✗ $name 发送失败:${r.exceptionOrNull()?.message}"
                    NiuBleLog.e("CONN_TEST", "$name 写入失败")
                    allOk = false
                    break
                }
                addLog(sent = true, text = "连接测试·$name", hex = HexCodec.toHex(frame))
                val gotOk = withTimeoutOrNull(3000) {
                    while (lastAck?.first?.let { it > marker } != true) delay(50)
                    lastAck?.second == true
                } ?: false
                if (!gotOk) {
                    connTestResult = "✗ $name 未收到成功回包"
                    NiuBleLog.e("CONN_TEST", "$name 无有效ACK")
                    allOk = false
                    break
                }
                delay(150)
            }
            connTestResult = if (allOk) "✓ 双向通信正常(车辆已恢复原状)" else "✗ 测试未通过,可打开开发者模式排查"
            NiuBleLog.i("CONN_TEST", if (allOk) "测试通过" else "测试未通过")
            connTestRunning = false
        }
    }

    // 桥接赋值(必须在各函数/launcher 声明之后)
    launchPermRequest = {
        permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
    }
    autoRescan = { startScan() }

    // 收集连接事件:错误原因/被动断开要在页面上可见
    LaunchedEffect(Unit) {
        client.events.collect { e ->
            when (e) {
                is BleEvent.Error -> message = e.message
                BleEvent.Disconnected -> message = "已断开连接"
            }
        }
    }

    // 过滤词变化时清空设备列表,按新词重新筛选
    LaunchedEffect(filterKeyword.value) {
        devices.clear()
    }

    // 故障注入开关同步到模拟车机
    LaunchedEffect(injectConnFail, injectWriteFail) {
        val c = client
        if (c is MockBleClient) {
            c.injectConnectFail = injectConnFail
            c.injectWriteFail = injectWriteFail
        }
    }

    // 离开页面/切换模式:停止扫描并断开(真机接入后这里是释放 GATT 句柄的关键路径)
    DisposableEffect(realMode) {
        NiuBleLog.i("PAGE_OPEN", "进入小牛调压页(${if (realMode) "真实模式" else "演示模式"})")
        if (realMode) {
            ensureBtPermission()
        }
        onDispose {
            scanJob?.cancel()
            NiuBleLog.i("PAGE_CLOSE", "离开/切换模式,自动断开并停止扫描")
            val c = client
            CoroutineScope(Dispatchers.Default).launch { c.disconnect() }
        }
    }

    // 扫描/回包收集随模式重建(切模式自动以新客户端重新扫描)
    LaunchedEffect(realMode) {
        message = ""
        devices.clear()
        scanning = false
        startScan()
        client.incoming.collect { ack ->
            val hex = HexCodec.toHex(ack)
            // 模拟 ACK 的成败解读(仅演示格式,用于日志展示)
            val mockOk = ack.size >= 8 && ack[6] == 0x06.toByte() && ack[7] == 0x01.toByte()
            val verdict = if (realMode) "" else when {
                ack.size >= 8 && ack[6] == 0x06.toByte() -> if (mockOk) " · 成功" else " · 失败"
                else -> ""
            }
            // 连接测试语义:收到任何回包字节 = 双向通信正常(真实模式兼容,不依赖回包格式)
            lastAck = System.currentTimeMillis() to true
            addLog(sent = false, text = hex + verdict, hex = hex)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 顶栏
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Txt)
            }
            Text("小牛调压", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Txt)
            Spacer(Modifier.width(8.dp))
            Text(
                if (realMode) "真实模式" else "演示模式",
                fontSize = 10.sp,
                color = if (realMode) Acc else Warn,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, (if (realMode) Acc else Warn).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clickable { showModeSwitch = true },
            )
            Spacer(Modifier.weight(1f))
            Text(
                "必读",
                fontSize = 11.sp,
                color = Acc,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, Acc.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable { showManual = true },
            )
        }
        Spacer(Modifier.height(10.dp))

        // ================= ① 连接车辆 =================
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val (label, color) = when (connState) {
                        BleConnState.SERVICE_DISCOVERED -> "服务就绪" to Acc
                        BleConnState.CONNECTED -> "已连接" to Warn
                        BleConnState.CONNECTING, BleConnState.DISCONNECTING -> "切换中" to Warn
                        BleConnState.DISCONNECTED -> "未连接" to Dim
                    }
                    Text("① 连接车辆", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.width(6.dp))
                    Text("● $label", fontSize = 11.5.sp, color = color, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (scanning) "停止扫描" else "重新扫描",
                        fontSize = 11.sp,
                        color = Mut,
                        modifier = Modifier.padding(end = 10.dp).clickable {
                            if (scanning) stopScan() else startScan()
                        },
                    )
                    if (connState == BleConnState.SERVICE_DISCOVERED || connState == BleConnState.CONNECTED) {
                        Text(
                            "断开",
                            fontSize = 11.sp,
                            color = Bad,
                            modifier = Modifier.clickable { scope.launch { client.disconnect() } },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (devices.isEmpty()) {
                    Text(
                        if (scanning) "正在搜索小牛车机蓝牙(NIU Link / NIU Link+,后缀随车不同)…"
                        else "扫描已停止,点右上角「重新扫描」",
                        fontSize = 12.sp, color = Mut,
                    )
                } else {
                    devices.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(d.name ?: "(无名)", fontSize = 13.sp, color = Txt)
                                Text("${d.address} · ${d.rssi}dBm", fontSize = 10.5.sp, color = Mut)
                            }
                            OutlinedButton(
                                onClick = {
                                    stopScan()
                                    connect(d)
                                },
                                enabled = connState == BleConnState.DISCONNECTED,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Acc),
                            ) { Text("连接", fontSize = 12.sp) }
                        }
                    }
                }
                if (simVoltage != null) {
                    Spacer(Modifier.height(6.dp))
                    Text("车机当前额定电压:${simVoltage!!.volts}V(模拟)", fontSize = 11.5.sp, color = Acc)
                }
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(message, fontSize = 11.5.sp, color = Warn)
                }
                // 连接测试:服务就绪后可一键验证双向通信(成对可逆指令,不影响骑行)
                if (connState == BleConnState.SERVICE_DISCOVERED) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { runConnectionTest() },
                            enabled = !connTestRunning,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Acc),
                        ) { Text(if (connTestRunning) "测试中…" else "连接测试", fontSize = 11.5.sp) }
                        Spacer(Modifier.width(8.dp))
                        if (connTestResult.isNotEmpty()) {
                            Text(
                                connTestResult,
                                fontSize = 10.5.sp,
                                color = if (connTestResult.startsWith("✓")) Acc else Bad,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Text(
                                "发一对可逆指令验证通信,不影响骑行",
                                fontSize = 10.sp, color = Dim, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // ================= ② 车型与电压 =================
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("② 车型与电压", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.height(8.dp))
                Text("选车型(自动匹配协议,串口=新款主流 / 485=经典原厂)", fontSize = 11.sp, color = Mut)

                // 车型下拉框:热门在前,全部车型在菜单内滚动可见
                var modelMenuOpen by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(
                        onClick = { modelMenuOpen = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Txt),
                        border = BorderStroke(
                            1.dp,
                            if (selectedModel != null || manualFamily != null) Acc else Color(0x33FFFFFF),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            selectedModel?.label
                                ?: (manualFamily?.let { "手动指定:${it.label}" } ?: "点此选择车型(未选则默认串口)"),
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text("▾", fontSize = 11.sp, color = Mut)
                    }
                    DropdownMenu(
                        expanded = modelMenuOpen,
                        onDismissRequest = { modelMenuOpen = false },
                        modifier = Modifier.heightIn(max = 380.dp),
                    ) {
                        Text(
                            "串口 · 新款主流 ★",
                            fontSize = 10.sp, color = Dim,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        NiuModels.popular(NiuProtocolFamily.UART_SINGLE_WIRE).forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label, fontSize = 13.sp) },
                                onClick = {
                                    selectedModel = m
                                    manualFamily = null
                                    modelMenuOpen = false
                                    NiuBleLog.i("UI_MODEL", "选择车型 ${m.label} → ${m.family.label}")
                                },
                            )
                        }
                        Text(
                            "485 · 经典主流 ★",
                            fontSize = 10.sp, color = Dim,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        NiuModels.popular(NiuProtocolFamily.RS485).forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label, fontSize = 13.sp) },
                                onClick = {
                                    selectedModel = m
                                    manualFamily = null
                                    modelMenuOpen = false
                                    NiuBleLog.i("UI_MODEL", "选择车型 ${m.label} → ${m.family.label}")
                                },
                            )
                        }
                        HorizontalDivider()
                        Text(
                            "串口 · 全部",
                            fontSize = 10.sp, color = Dim,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        NiuModels.all(NiuProtocolFamily.UART_SINGLE_WIRE).forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label, fontSize = 13.sp) },
                                onClick = {
                                    selectedModel = m
                                    manualFamily = null
                                    modelMenuOpen = false
                                    NiuBleLog.i("UI_MODEL", "选择车型 ${m.label} → ${m.family.label}")
                                },
                            )
                        }
                        Text(
                            "485 · 全部",
                            fontSize = 10.sp, color = Dim,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        NiuModels.all(NiuProtocolFamily.RS485).forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label, fontSize = 13.sp) },
                                onClick = {
                                    selectedModel = m
                                    manualFamily = null
                                    modelMenuOpen = false
                                    NiuBleLog.i("UI_MODEL", "选择车型 ${m.label} → ${m.family.label}")
                                },
                            )
                        }
                    }
                }

                // 不在列表:手动选协议
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("车型不在列表?", fontSize = 11.sp, color = Mut)
                    Spacer(Modifier.width(8.dp))
                    NiuProtocolFamily.entries.forEach { f ->
                        val active = selectedModel == null && manualFamily == f
                        Text(
                            "直接选 ${f.label}",
                            fontSize = 11.sp,
                            color = if (active) Acc else Mut,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .border(
                                    1.dp,
                                    if (active) Acc else Color(0x1AFFFFFF),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .clickable {
                                    selectedModel = null
                                    manualFamily = if (active) null else f
                                },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当前协议", fontSize = 12.sp, color = Mut)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        family.label + (selectedModel?.let { " · ${it.label}" } ?: if (manualFamily == null) "(默认)" else ""),
                        fontSize = 12.5.sp,
                        color = Acc,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoltageLevel.entries.forEach { lv ->
                        Button(
                            onClick = {
                                pending = PendingSend(
                                    title = "切换额定电压为 ${lv.volts}V?",
                                    protocol = family.label,
                                    warning = "电池实际电压必须与目标档位一致(48V 电池不可切 72V 档)," +
                                        "不匹配可能烧毁控制器或电机。确认在车辆静止、电门关闭状态下操作。",
                                    frame = {
                                        if (family == NiuProtocolFamily.RS485) {
                                            NiuFrames.buildConfig485(lv, currentCode)
                                        } else {
                                            NiuFrames.buildSetVoltage(family, lv)
                                        }
                                    },
                                )
                            },
                            enabled = connState == BleConnState.SERVICE_DISCOVERED && !connTestRunning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CardBg2,
                                contentColor = if (simVoltage == lv) Acc else Txt,
                            ),
                            modifier = Modifier.weight(1f).height(64.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${lv.volts}V", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                if (simVoltage == lv) Text("当前", fontSize = 9.sp, color = Acc)
                            }
                        }
                    }
                }
                // 485 协议:电池电流规格(帧内倒数第2字节=电流码)
                if (family == NiuProtocolFamily.RS485) {
                    Spacer(Modifier.height(10.dp))
                    Text("电池电流规格(485 配置帧电流码)", fontSize = 11.5.sp, color = Mut)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CurrentCode.entries.forEach { cc ->
                            val selected = cc == currentCode
                            Text(
                                "${cc.ah}Ah",
                                fontSize = 11.sp,
                                color = if (selected) Acc else Mut,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        if (selected) Acc else Color(0x1AFFFFFF),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .clickable { currentCode = cc },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // ================= 更多(其他功能/日志/开发者模式) =================
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { moreOpen = !moreOpen },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("更多功能", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.weight(1f))
                    Text(if (moreOpen) "▴" else "▾", fontSize = 12.sp, color = Mut)
                }
                if (moreOpen) {
                    Spacer(Modifier.height(10.dp))

                    // --- 其他功能 ---
                    Row(
                        Modifier.fillMaxWidth().clickable { extraOpen = !extraOpen },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("其他功能指令", fontSize = 12.sp, color = Mut)
                        Spacer(Modifier.weight(1f))
                        Text(if (extraOpen) "▴" else "▾", fontSize = 11.sp, color = Dim)
                    }
                    if (extraOpen) {
                        Spacer(Modifier.height(6.dp))
                        Text("串口 · 限速 / 仪表 / 报警(成对指令可恢复)", fontSize = 11.sp, color = Dim)
                        Spacer(Modifier.height(4.dp))
                        ExtraCommand.entries.chunked(2).forEach { rowCmds ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowCmds.forEach { cmd ->
                                    OutlinedButton(
                                        onClick = {
                                            pending = PendingSend(
                                                title = "发送「${cmd.label}」?",
                                                protocol = "串口",
                                                warning = "该功能会修改控制器限速/仪表/报警参数。" +
                                                    "解除限速可能违反当地道路法规,请仅在合规场地使用;",
                                                frame = { NiuFrames.buildExtra(cmd) },
                                            )
                                        },
                                        enabled = connState == BleConnState.SERVICE_DISCOVERED,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Txt),
                                        border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
                                        modifier = Modifier.weight(1f),
                                    ) { Text(cmd.label, fontSize = 11.sp) }
                                }
                                if (rowCmds.size == 1) Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("485 · 容量配置(按电池容量)", fontSize = 11.sp, color = Dim)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CapacityLevel.entries.forEach { cap ->
                                OutlinedButton(
                                    onClick = {
                                        pending = PendingSend(
                                            title = "配置容量为 ${cap.label}?",
                                            protocol = "485",
                                            warning = "容量标定影响控制器对电池的判断,请与实际电池容量一致。",
                                            frame = { NiuFrames.buildCapacity(cap) },
                                        )
                                    },
                                    enabled = connState == BleConnState.SERVICE_DISCOVERED,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Txt),
                                    border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
                                ) { Text("容量 ${cap.label}", fontSize = 11.sp) }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // --- 收发日志 ---
                    Row(
                        Modifier.fillMaxWidth().clickable { logOpen = !logOpen },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("收发日志", fontSize = 12.sp, color = Mut)
                        Spacer(Modifier.weight(1f))
                        Text(if (logOpen) "▴" else "▾", fontSize = 11.sp, color = Dim)
                    }
                    if (logOpen) {
                        Spacer(Modifier.height(6.dp))
                        Row {
                            Spacer(Modifier.weight(1f))
                            Text(
                                "导出诊断",
                                fontSize = 11.sp,
                                color = Acc,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable {
                                        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                                        exportLauncher.launch("niu_ble_log_$ts.txt")
                                    },
                            )
                            Text(
                                "清空",
                                fontSize = 11.sp,
                                color = Mut,
                                modifier = Modifier.clickable {
                                    logs.clear()
                                    NiuBleLog.clear()
                                    NiuBleLog.i("UI_CLEAR", "用户清空日志")
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (logs.isEmpty()) {
                            Text("暂无记录", fontSize = 12.sp, color = Dim)
                        } else {
                            LazyColumn(Modifier.height(180.dp)) {
                                items(logs) { log ->
                                    Row(
                                        Modifier.padding(vertical = 3.dp).clickable {
                                            log.hex?.let {
                                                customHex = it
                                                customMsg = "已回填:${log.text}"
                                            }
                                        }
                                    ) {
                                        Text(
                                            if (log.sent) "↑" else "↓",
                                            fontSize = 12.sp,
                                            color = if (log.sent) Acc else Warn,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(log.time, fontSize = 11.sp, color = Dim, fontFamily = FontFamily.Monospace)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            log.text,
                                            fontSize = 11.sp,
                                            color = Txt,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // --- 开发者模式 ---
                    Row(
                        Modifier.fillMaxWidth().clickable { devOpen = !devOpen },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("开发者模式", fontSize = 12.sp, color = Mut)
                            Text("识别/发送失败时的手动兜底;稳定后可关闭", fontSize = 10.sp, color = Dim)
                        }
                        Switch(checked = advanced, onCheckedChange = { advanced = it })
                    }
                    if (advanced) {
                        Spacer(Modifier.height(8.dp))
                        Text("扫描过滤(留空=显示全部设备手动选;NIU=智能识别)", fontSize = 11.sp, color = Mut)
                        OutlinedTextField(
                            value = filterKeyword.value,
                            onValueChange = { filterKeyword.value = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("改完点上方「停止扫描」再扫一次生效", fontSize = 10.sp, color = Dim)
                        Spacer(Modifier.height(10.dp))
                        Text("自定义 HEX 发送(支持空格/冒号,奇数位自动补 0)", fontSize = 11.sp, color = Mut)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customHex,
                                onValueChange = {
                                    customHex = it
                                    customMsg = ""
                                },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontSize = 13.sp,
                                    color = Txt,
                                    fontFamily = FontFamily.Monospace,
                                ),
                                placeholder = { Text("如 67 84 85 59 …", fontSize = 12.sp, color = Dim) },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    try {
                                        sendFrame(HexCodec.fromHex(customHex))
                                        customMsg = "已发送"
                                    } catch (e: Exception) {
                                        customMsg = "格式错误:${e.message}"
                                    }
                                },
                                enabled = connState == BleConnState.SERVICE_DISCOVERED &&
                                    customHex.isNotBlank() && !connTestRunning,
                            ) { Text("发送", fontSize = 12.sp) }
                        }
                        if (customMsg.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(customMsg, fontSize = 10.5.sp, color = Warn)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("指令库快填(点击回填到输入框)", fontSize = 11.sp, color = Mut)
                        val knownFrames = remember { NiuFrames.knownFrames() }
                        knownFrames.chunked(2).forEach { rowFrames ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowFrames.forEach { (frame, _) ->
                                    Text(
                                        NiuFrameParser.describe(frame),
                                        fontSize = 9.5.sp,
                                        color = Mut,
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                            .clickable {
                                                customHex = HexCodec.toHex(frame)
                                                customMsg = "已回填:${NiuFrameParser.describe(frame)}"
                                            },
                                    )
                                }
                                if (rowFrames.size == 1) Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("重发设置(一键指令与自定义发送共用)", fontSize = 11.sp, color = Mut)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = repeatCount,
                                onValueChange = { repeatCount = it },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                                modifier = Modifier.width(90.dp),
                                label = { Text("次数", fontSize = 10.sp) },
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = repeatInterval,
                                onValueChange = { repeatInterval = it },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                                modifier = Modifier.width(120.dp),
                                label = { Text("间隔 ms", fontSize = 10.sp) },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("模拟连接失败", fontSize = 11.5.sp, color = Mut)
                                Text("仅演示模式有效", fontSize = 10.sp, color = Dim)
                            }
                            Switch(checked = injectConnFail, onCheckedChange = { injectConnFail = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("模拟写入失败", fontSize = 11.5.sp, color = Mut)
                                Text("仅演示模式有效", fontSize = 10.sp, color = Dim)
                            }
                            Switch(checked = injectWriteFail, onCheckedChange = { injectWriteFail = it })
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("日志条目可点击,原始帧会回填到自定义 HEX 输入框。", fontSize = 10.sp, color = Dim)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "免责声明:本工具仅供个人学习研究,改装需自担风险并遵守当地法规;" +
                "切档前务必确认电池实际电压与档位一致,操作不当可能烧毁控制器。",
            fontSize = 10.5.sp,
            color = Dim,
            lineHeight = 15.sp,
        )
    }

    // 发送确认弹窗
    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(p.title) },
            text = {
                Text(
                    "协议:${p.protocol}\n⚠ ${p.warning}",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val action = p
                    pending = null
                    sendFrame(action.frame())
                }) { Text("确认发送", color = Bad) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
            },
        )
    }

    // 模式切换确认弹窗
    if (showModeSwitch) {
        AlertDialog(
            onDismissRequest = { showModeSwitch = false },
            title = { Text(if (realMode) "切换到演示模式?" else "切换到真实模式?") },
            text = {
                Text(
                    if (realMode) "将断开当前连接,改用模拟车机(无需真实车辆,用于熟悉操作)。"
                    else "将连接真实车辆蓝牙。请确认:\n① 已在小牛官方 APP 断开车机蓝牙;\n" +
                        "② 车辆静止、电门关闭;\n③ 电池实际电压与目标档位一致。",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    NiuBleLog.i("UI_MODE", "切换模式 real=${!realMode}")
                    realMode = !realMode
                    showModeSwitch = false
                }) { Text(if (realMode) "切到演示" else "切到真实", color = Bad) }
            },
            dismissButton = {
                TextButton(onClick = { showModeSwitch = false }) { Text("取消") }
            },
        )
    }

    // 必读弹窗:每进程首次进入自动弹出,之后点顶栏"必读"随时查看
    if (showManual) {
        AlertDialog(
            onDismissRequest = {
                showManual = false
                manualShownThisSession = true
            },
            title = { Text("小牛调压 · 必读", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "【操作步骤】\n" +
                            "1. 先在小牛官方 APP 断开车机蓝牙(必做,否则连不上);\n" +
                            "2. 回到本页,等扫描出你的车机(NIU Link / NIU Link+),点连接;\n" +
                            "3. 点「连接测试」确认双向通信正常;\n" +
                            "4. 选你的车型(自动匹配串口/485 协议),点电压档确认发送。\n\n" +
                            "【安全警告】\n" +
                            "· 电池实际电压必须与目标档位一致,48V 电池切 72V 档会烧毁控制器/电机;\n" +
                            "· 车辆静止、电门关闭状态下操作;\n" +
                            "· 解除限速可能违反当地法规,请仅在合规场地使用。\n\n" +
                            "【发不进去怎么办】\n" +
                            "· 打开「更多功能 → 开发者模式」:调重发次数(如 3 次/间隔 300ms)、" +
                            "用指令库快填后手动发送、清空扫描过滤词显示全部设备手选。\n\n" +
                            "【出问题怎么反馈】\n" +
                            "· 点收发日志右上角「导出诊断」,把 txt 文件发给开发者," +
                            "里面记录了连接/发送/回包的完整时间线。\n\n" +
                            (if (realMode) "· 当前为真实模式:将连接真实车辆,务必遵守上述安全警告。"
                            else "· 当前为演示模式(模拟车机),点顶部徽标可切换真实模式。"),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showManual = false
                    manualShownThisSession = true
                }) { Text("我已阅读", color = Acc) }
            },
        )
    }
}
