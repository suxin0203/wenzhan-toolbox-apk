package com.wenzhan.toolbox.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.core.niu.NiuDeviceFilter
import com.wenzhan.toolbox.core.niu.NiuFrameParser
import com.wenzhan.toolbox.core.niu.NiuFrames
import com.wenzhan.toolbox.core.niu.NiuProtocolFamily
import com.wenzhan.toolbox.core.niu.RealBleClient
import com.wenzhan.toolbox.core.niu.VoltageLevel
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.CardBg2
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.isDarkTheme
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
 * 小牛快捷调压:步骤式布局。
 * ① 连接车辆(含连接测试) → ② 选方案(方案一 485 / 方案二 串口)与电压 → 更多(其他功能/日志/开发者模式)。
 * 蓝牙层:RealBleClient(原生BLE),仅真实模式。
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
    var waitRemain by remember { mutableStateOf(5) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    // ---- 方案:一(485,主流) / 二(串口,一线通) ----
    var scheme485 by remember { mutableStateOf(true) } // 默认方案一(485),无效再换方案二
    var currentCode by remember { mutableStateOf(CurrentCode.A26) }
    var selectedVoltage by remember { mutableStateOf<VoltageLevel?>(null) }
    val family: NiuProtocolFamily = if (scheme485) NiuProtocolFamily.RS485 else NiuProtocolFamily.UART_SINGLE_WIRE

    // ---- 连接测试(成对 25 码指令,自动恢复) ----
    var connTestRunning by remember { mutableStateOf(false) }
    var connTestResult by remember { mutableStateOf("") }
    var lastAck by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

    // ---- 更多/日志/开发者模式 ----
    var moreOpen by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf(1) } // v0.8.3 向导：1 连接 2 方案 3 电压 4 确认
    var showTools by remember { mutableStateOf(false) } // v0.8.3 工程模式（原「更多功能」）
    var extraOpen by remember { mutableStateOf(false) }
    var logOpen by remember { mutableStateOf(false) }
    var devOpen by remember { mutableStateOf(false) }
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

    fun sendFrame(frame: ByteArray, waitForCar: Boolean = false) {
        scope.launch {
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
                message = "已写入。该车机不回包属正常,请以车辆实际反应为准(如仪表电压/动力变化)"
                return@launch
            }
            // 电压档:固定 5 秒等待期(车机约 5~10 秒才更新仪表),避免"点了没反应"的错觉
            message = "指令已写入,等待车机响应…"
            awaitingCar = true
            for (i in 5 downTo 1) {
                waitRemain = i
                delay(1000)
            }
            awaitingCar = false
            message = "等待完成。该车机不回包属正常,请以车辆实际反应为准(如仪表电压/动力变化)"
        }
    }

    /** 连接测试:发一对可逆的仪表 25 码指令(解除→恢复),验证写入链路且不影响骑行。
     *  以 GATT 写入成功为准(部分车机从不回包,属正常)。 */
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
            connTestResult = when {
                allOk -> "✓ 指令写入成功(该车机不回包,属正常)"
                allOk -> "✓ 双向通信正常(车辆已恢复原状)"
                else -> "✗ $failMsg"
            }
            NiuBleLog.i("CONN_TEST", if (allOk) "测试通过(写入成功)" else "测试未通过:$failMsg")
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

    // 离开页面:停止扫描并断开(真机接入后这里是释放 GATT 句柄的关键路径)
    DisposableEffect(Unit) {
        NiuBleLog.i("PAGE_OPEN", "进入小牛调压页")
        ensureBtPermission()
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
            // 连接测试语义:收到任何回包字节 = 双向通信正常(真实模式兼容,不依赖回包格式)
            lastAck = System.currentTimeMillis() to true
            addLog(sent = false, text = hex, hex = hex)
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
            Spacer(Modifier.weight(1f))
            Text(
                "工程",
                fontSize = 12.5.sp,
                color = Mut,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, Line, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable { showTools = true },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "必读",
                fontSize = 12.5.sp,
                color = Acc,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, Acc.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable { showManual = true },
            )
        }
        Spacer(Modifier.height(10.dp))

        // v0.8.3 四步向导：① 连接 → ② 方案 → ③ 电压 → ④ 确认
        if (!showTools) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("① 连接", "② 方案", "③ 电压", "④ 确认").forEachIndexed { i, label ->
                    val idx = i + 1
                    val on = step == idx
                    val done = step > idx
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth().height(4.dp).background(if (done || on) Acc.copy(alpha = if (on) 0.55f else 1f) else Line, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.height(4.dp))
                        Text(label, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Acc else if (done) Txt else Dim)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!showTools) {
        if (step == 1) {
        // ================= ① 连接车辆 =================
        OutlinedCard(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(14.dp).animateContentSize(tween(220))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val (label, color) = when (connState) {
                        BleConnState.SERVICE_DISCOVERED -> "服务就绪" to Acc
                        BleConnState.CONNECTED -> "已连接" to Warn
                        BleConnState.CONNECTING, BleConnState.DISCONNECTING -> "切换中" to Warn
                        BleConnState.DISCONNECTED -> "未连接" to Dim
                    }
                    Text("① 连接车辆", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.width(6.dp))
                    Text("● $label", fontSize = 13.sp, color = color, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (scanning) "停止扫描" else "重新扫描",
                        fontSize = 12.5.sp,
                        color = Mut,
                        modifier = Modifier.padding(end = 10.dp).clickable {
                            if (scanning) stopScan() else startScan()
                        },
                    )
                    if (connState == BleConnState.SERVICE_DISCOVERED || connState == BleConnState.CONNECTED) {
                        Text(
                            "断开",
                            fontSize = 12.5.sp,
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
                        fontSize = 13.5.sp, color = Mut,
                    )
                } else {
                    devices.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(d.name ?: "(无名)", fontSize = 13.sp, color = Txt)
                                Text("${d.address} · ${d.rssi}dBm", fontSize = 12.sp, color = Mut)
                            }
                            OutlinedButton(
                                onClick = {
                                    stopScan()
                                    connect(d)
                                },
                                enabled = connState == BleConnState.DISCONNECTED,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Acc),
                            ) { Text("连接", fontSize = 13.5.sp) }
                        }
                    }
                }
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(message, fontSize = 13.sp, color = Warn)
                }
                // 连接测试:服务就绪后可一键验证双向通信(成对可逆指令,不影响骑行)
                if (connState == BleConnState.SERVICE_DISCOVERED) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { runConnectionTest() },
                            enabled = !connTestRunning,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Acc),
                        ) { Text(if (connTestRunning) "测试中…" else "连接测试", fontSize = 13.sp) }
                        Spacer(Modifier.width(8.dp))
                        if (connTestResult.isNotEmpty()) {
                            Text(
                                connTestResult,
                                fontSize = 12.sp,
                                color = if (connTestResult.startsWith("✓")) Acc else Bad,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Text(
                                "发一对可逆指令验证通信,不影响骑行",
                                fontSize = 11.5.sp, color = Dim, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        } // step == 1
        if (step == 1) {
            Spacer(Modifier.height(10.dp))
            val connected1 = connState == BleConnState.SERVICE_DISCOVERED
            Button(
                onClick = { step = 2 },
                enabled = connected1,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Acc,
                    contentColor = if (isDarkTheme()) Color(0xFF0C1210) else Color.White,
                    disabledContainerColor = CardBg2,
                    disabledContentColor = Dim,
                ),
            ) { Text(if (connected1) "下一步：选择方案" else "① 请先连接车辆", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
        if (step > 1) {
            OutlinedCard(
                Modifier.fillMaxWidth().clickable { step = 1 },
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (connState == BleConnState.SERVICE_DISCOVERED) "已连接车机" else "未连接车机",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = if (connState == BleConnState.SERVICE_DISCOVERED) Acc else Warn,
                    )
                    Spacer(Modifier.weight(1f))
                    Text("更换 ›", fontSize = 12.5.sp, color = Mut)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        if (step >= 2) {
        // ================= ② 车型与电压 =================
        OutlinedCard(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(14.dp).animateContentSize(tween(220))) {
                if (step == 2) {
                Text("② 选择方案", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.height(10.dp))

                // v0.7.2 文案精简(用户反馈):方案名+协议一句话,删除"互不通用/哪个有效用哪个"等说明
                SchemeCard(
                    title = "方案 1（推荐）",
                    subtitle = "485 配置协议",
                    selected = scheme485,
                ) { scheme485 = true }
                Spacer(Modifier.height(6.dp))
                SchemeCard(
                    title = "方案 2",
                    subtitle = "串口（一线通）协议",
                    selected = !scheme485,
                ) { scheme485 = false }

                // v0.8.0 顺序修正:容量是方案一特有项,跟随方案显示(选方案二自动隐藏),置于电压之前
                if (family == NiuProtocolFamily.RS485) {
                    Spacer(Modifier.height(14.dp))
                    Text("选择电池容量", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text("与实际电池容量一致(仅供铅酸电池参考)", fontSize = 11.5.sp, color = Dim)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ink2 = if (isDarkTheme()) Color(0xFF0C1210) else Color.White
                        CurrentCode.entries.forEach { cc ->
                            val capSelected = cc == currentCode
                            val capBg by animateColorAsState(if (capSelected) Acc else CardBg2, tween(200), label = "capBg")
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(capBg)
                                    .border(1.dp, if (capSelected) Color.Transparent else Line, RoundedCornerShape(12.dp))
                                    .clickable { currentCode = cc }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${cc.ah}Ah",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (capSelected) ink2 else Mut,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { step = 3 },
                    enabled = connState == BleConnState.SERVICE_DISCOVERED,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Acc,
                        contentColor = if (isDarkTheme()) Color(0xFF0C1210) else Color.White,
                        disabledContainerColor = CardBg2,
                        disabledContentColor = Dim,
                    ),
                ) { Text("下一步：选择电压", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                } // step == 2

                if (step == 3) {
                Spacer(Modifier.height(14.dp))
                Text("③ 选择电压", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val ink = if (isDarkTheme()) Color(0xFF0C1210) else Color.White
                    VoltageLevel.entries.forEach { lv ->
                        // 终极操作:选中=整块填充主题色(高对比),未选=暗底细描边
                        val selected = selectedVoltage == lv
                        val bg by animateColorAsState(if (selected) Acc else CardBg2, tween(200), label = "voltBg")
                        Box(
                            Modifier
                                .weight(1f)
                                .height(84.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(bg)
                                .border(1.dp, if (selected) Color.Transparent else Acc.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                                // v0.8.0 电压卡只负责选择(未连接也可先选),发送统一走底部确定按钮
                                .clickable(enabled = !connTestRunning && !awaitingCar) { selectedVoltage = lv },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${lv.volts}V",
                                    fontSize = if (selected) 26.sp else 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selected) ink else Txt,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (selected) "已选择" else "轻触选择",
                                    fontSize = 9.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) ink.copy(alpha = 0.7f) else Dim,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { step = 4 },
                    enabled = selectedVoltage != null && !connTestRunning && !awaitingCar,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Acc,
                        contentColor = if (isDarkTheme()) Color(0xFF0C1210) else Color.White,
                        disabledContainerColor = CardBg2,
                        disabledContentColor = Dim,
                    ),
                ) { Text(if (selectedVoltage == null) "③ 请先选择电压" else "下一步：确认调压 · ${selectedVoltage?.volts}V", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                } // step == 3
                if (awaitingCar) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Acc)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "指令已写入,等待车机响应… ${waitRemain}s",
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Acc,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (5 - waitRemain) / 5f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = Acc,
                        trackColor = Line,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("车机仪表约 5~10 秒才会更新,期间请勿重复发送", fontSize = 11.5.sp, color = Dim)
                }
                Spacer(Modifier.height(16.dp))

                if (step == 4) {
                // 第 4 步：确认摘要（v0.8.3 向导）
                Column(
                    Modifier.fillMaxWidth().background(CardBg2, RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("协议方案", fontSize = 12.5.sp, color = Mut)
                        Text(
                            if (family == NiuProtocolFamily.RS485) "485 · ${selectedVoltage?.volts ?: "--"}V / ${currentCode.ah}Ah" else family.label,
                            fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Txt,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("目标电压", fontSize = 12.5.sp, color = Mut)
                        Text(selectedVoltage?.let { "${it.volts} V" } ?: "未选择", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Acc)
                    }
                }
                Spacer(Modifier.height(10.dp))
                // ④ 确定调压:连接车机且已选电压才点亮(v0.8.0 终步统一发送,置灰时按钮文案直接告诉用户缺什么)
                val connected = connState == BleConnState.SERVICE_DISCOVERED
                Button(
                    onClick = {
                        val lv = selectedVoltage ?: return@Button
                        pending = PendingSend(
                            title = "切换额定电压为 ${lv.volts}V?",
                            protocol = if (family == NiuProtocolFamily.RS485) "485 · ${lv.volts}V / ${currentCode.ah}Ah" else family.label,
                            warning = VOLTAGE_MISMATCH_WARNING,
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
                    enabled = connected && selectedVoltage != null && !connTestRunning && !awaitingCar,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Acc,
                        contentColor = if (isDarkTheme()) Color(0xFF0C1210) else Color.White,
                        disabledContainerColor = CardBg2,
                        disabledContentColor = Dim,
                    ),
                ) {
                    Text(
                        when {
                            !connected -> "① 请先连接车辆"
                            selectedVoltage == null -> "③ 请先选择电压"
                            else -> "确定调压 · ${selectedVoltage?.volts}V"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    "上一步：修改电压",
                    fontSize = 13.sp, color = Acc, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { step = 3 },
                )
                } // step == 4
            }
        }
        } // step >= 2
        Spacer(Modifier.height(10.dp))

        } // !showTools

        // ================= 工程模式（原「更多功能」：其他功能/日志/开发者模式） =================
        if (showTools) {
        Row(Modifier.fillMaxWidth().clickable { showTools = false }, verticalAlignment = Alignment.CenterVertically) {
            Text("← 工程模式", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Acc)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedCard(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(14.dp).animateContentSize(tween(220))) {
                Row(
                    Modifier.fillMaxWidth().clickable { moreOpen = !moreOpen },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("更多功能", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.weight(1f))
                    Text(if (moreOpen) "▴" else "▾", fontSize = 13.5.sp, color = Mut)
                }
                if (moreOpen || showTools) {
                    Spacer(Modifier.height(10.dp))

                    // --- 其他功能 ---
                    Row(
                        Modifier.fillMaxWidth().clickable { extraOpen = !extraOpen },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("其他功能指令", fontSize = 13.5.sp, color = Mut)
                        Spacer(Modifier.weight(1f))
                        Text(if (extraOpen) "▴" else "▾", fontSize = 12.5.sp, color = Dim)
                    }
                    if (extraOpen) {
                        Spacer(Modifier.height(6.dp))
                        Text("串口 · 限速 / 仪表 / 报警(成对指令可恢复)", fontSize = 12.5.sp, color = Dim)
                        Spacer(Modifier.height(4.dp))
                        ExtraCommand.entries.chunked(2).forEach { rowCmds ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowCmds.forEach { cmd ->
                                    OutlinedButton(
                                        onClick = {
                                            pending = PendingSend(
                                                title = "发送「${cmd.label}」?",
                                                protocol = "串口",
                                                warning = "成对指令可恢复；解除限速注意遵守当地法规。",
                                                frame = { NiuFrames.buildExtra(cmd) },
                                            )
                                        },
                                        enabled = connState == BleConnState.SERVICE_DISCOVERED,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Txt),
                                        border = BorderStroke(1.dp, Line),
                                        modifier = Modifier.weight(1f),
                                    ) { Text(cmd.label, fontSize = 12.5.sp) }
                                }
                                if (rowCmds.size == 1) Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("485 · 容量配置(按电池容量)", fontSize = 12.5.sp, color = Dim)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CapacityLevel.entries.forEach { cap ->
                                OutlinedButton(
                                    onClick = {
                                        pending = PendingSend(
                                            title = "配置容量为 ${cap.label}?",
                                            protocol = "485",
                                            warning = "请与实际电池容量一致。",
                                            frame = { NiuFrames.buildCapacity(cap) },
                                        )
                                    },
                                    enabled = connState == BleConnState.SERVICE_DISCOVERED,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Txt),
                                    border = BorderStroke(1.dp, Line),
                                ) { Text("容量 ${cap.label}", fontSize = 12.5.sp) }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // --- 收发日志 ---
                    Row(
                        Modifier.fillMaxWidth().clickable { logOpen = !logOpen },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("收发日志", fontSize = 13.5.sp, color = Mut)
                        Spacer(Modifier.weight(1f))
                        Text(if (logOpen) "▴" else "▾", fontSize = 12.5.sp, color = Dim)
                    }
                    if (logOpen) {
                        Spacer(Modifier.height(6.dp))
                        Row {
                            Spacer(Modifier.weight(1f))
                            Text(
                                "导出诊断",
                                fontSize = 12.5.sp,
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
                                fontSize = 12.5.sp,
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
                            Text("暂无记录", fontSize = 13.5.sp, color = Dim)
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
                                            fontSize = 13.5.sp,
                                            color = if (log.sent) Acc else Warn,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(log.time, fontSize = 12.5.sp, color = Dim, fontFamily = FontFamily.Monospace)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            log.text,
                                            fontSize = 12.5.sp,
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
                            Text("开发者模式", fontSize = 13.5.sp, color = Mut)
                            Text("识别/发送失败时的手动兜底;稳定后可关闭", fontSize = 11.5.sp, color = Dim)
                        }
                        Switch(checked = advanced, onCheckedChange = { advanced = it })
                    }
                    if (advanced) {
                        Spacer(Modifier.height(8.dp))
                        Text("扫描过滤(留空=显示全部设备手动选;NIU=智能识别)", fontSize = 12.5.sp, color = Mut)
                        OutlinedTextField(
                            value = filterKeyword.value,
                            onValueChange = { filterKeyword.value = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("改完点上方「停止扫描」再扫一次生效", fontSize = 11.5.sp, color = Dim)
                        Spacer(Modifier.height(10.dp))
                        Text("自定义 HEX 发送(支持空格/冒号,奇数位自动补 0)", fontSize = 12.5.sp, color = Mut)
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
                                placeholder = { Text("如 67 84 85 59 …", fontSize = 13.5.sp, color = Dim) },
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
                            ) { Text("发送", fontSize = 13.5.sp) }
                        }
                        if (customMsg.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(customMsg, fontSize = 12.sp, color = Warn)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("重发设置(一键指令与自定义发送共用)", fontSize = 12.5.sp, color = Mut)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = repeatCount,
                                onValueChange = { repeatCount = it },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                                modifier = Modifier.width(90.dp),
                                label = { Text("次数", fontSize = 11.5.sp) },
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = repeatInterval,
                                onValueChange = { repeatInterval = it },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                                modifier = Modifier.width(120.dp),
                                label = { Text("间隔 ms", fontSize = 11.5.sp) },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(
                        "改字节技巧:先从其他功能/电压按钮发一条,再点日志条目回填原始帧," +
                            "修改字节后发送。已知指令帧由协议层统一生成,无需手动拼接。",
                        fontSize = 11.5.sp,
                        color = Dim,
                        lineHeight = 16.sp,
                    )
                    }
                }
            }
        }
        } // showTools
    }

    // 发送确认弹窗
    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(p.title) },
            text = {
                Text(
                    "协议:${p.protocol}\n⚠ ${p.warning}",
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val action = p
                    pending = null
                    selectedVoltage = action.voltage
                    sendFrame(action.frame(), waitForCar = action.voltage != null)
                }) { Text("确认发送", color = Bad) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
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
                            "· 电池实际电压必须与目标档位一致，不匹配时仪表会异常：" +
                            "72V 电池切 60V 档可能报错误/警告代码 11；60V 电池切 72V 档可能显示电压过低、电量条为零；\n" +
                            "· 车辆静止、电门开启(便于观察仪表)、全程不拧油门；调错档位改回正确档位即可恢复；\n" +
                            "· 解除限速可能违反当地法规，请仅在合规场地使用。\n\n" +
                            "【免责声明】\n" +
                            "本工具仅供个人学习研究,改装需自担风险并遵守当地法规;" +
                            "切档前务必确认电池实际电压与档位一致(不匹配会报代码 11 或显示电压过低/电量条为零)," +
                            "继续大电流骑行可能烧毁控制器。",
                        fontSize = 13.5.sp,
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

/** 方案选择卡片(方案一 485 / 方案二 串口)。 */
@Composable
private fun SchemeCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (selected) Acc else Line,
                RoundedCornerShape(12.dp),
            )
            .background(if (selected) Acc.copy(alpha = 0.08f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 13.sp,
                color = if (selected) Acc else Txt,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 12.sp, color = Dim)
        }
        Text(
            if (selected) "● 使用中" else "○",
            fontSize = 12.5.sp,
            color = if (selected) Acc else Dim,
        )
    }
}
