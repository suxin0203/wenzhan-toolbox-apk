package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class FrameLog(val time: String, val sent: Boolean, val text: String, val hex: String?)

private val TIME_FMT = SimpleDateFormat("HH:mm:ss", Locale.CHINA)

/** 必读弹窗每个应用进程只自动弹一次;之后点顶栏"必读"随时可看。 */
private var manualShownThisSession = false

/** 待确认的发送动作(调压/其他功能/容量共用一个确认弹窗)。 */
private class PendingSend(
    val title: String,
    val protocol: String,
    val warning: String,
    val frame: () -> ByteArray,
)

/**
 * 小牛快捷调压(演示模式)。
 * 蓝牙层当前为 MockBleClient(模拟车机);指令帧已由单测逐字节钉死。
 * 里程碑2 真机接入:NiuGattMatcher 按"8ec94e 基型 + 特征属性"自动找服务/收发特征
 * (真实设备 UUID 尾段会变,不能精确匹配),write 用 WRITE_NO_RESPONSE。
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
    var family by remember { mutableStateOf(NiuProtocolFamily.UART_SINGLE_WIRE) }
    var currentCode by remember { mutableStateOf(CurrentCode.A26) }
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<PendingSend?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    // ---- 测试模式(真机验证稳定后默认改 false) ----
    var advanced by remember { mutableStateOf(true) }
    val filterKeyword = remember { mutableStateOf("NIU") }
    var customHex by remember { mutableStateOf("") }
    var customMsg by remember { mutableStateOf("") }
    var repeatCount by remember { mutableStateOf("1") }
    var repeatInterval by remember { mutableStateOf("300") }
    var injectConnFail by remember { mutableStateOf(false) }
    var injectWriteFail by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(!manualShownThisSession) }

    // 权限申请/授权后重扫的桥接(声明顺序解耦,具体赋值在下方各函数定义之后)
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
                    val header = "小牛调压 BLE 诊断日志 | mode=${if (realMode) "real" else "demo"} | " +
                        "导出时间 ${TIME_FMT.format(Date())}\n"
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
            // 测试模式支持重发:次数/间隔可调(教程"不行就多重复操作几次")
            val times = repeatCount.toIntOrNull()?.coerceIn(1, 20) ?: 1
            val gap = repeatInterval.toLongOrNull()?.coerceIn(0, 5000) ?: 300L
            NiuBleLog.i("UI_SEND", "发起发送 ${NiuFrameParser.describe(frame)} 次数=$times 间隔=${gap}ms")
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

    // 桥接赋值(必须在各函数/launcher 声明之后)
    launchPermRequest = {
        permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
    }
    autoRescan = { startScan() }

    // 指令库(remember 缓存,避免每次重组重建 16 条帧)
    val knownFrames = remember { NiuFrames.knownFrames() }

    // 过滤词变化时清空设备列表,按新词重新筛选(模拟车机会周期性重新广播,列表自动补回)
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

    // 收集连接事件:错误原因/被动断开要在页面上可见
    LaunchedEffect(Unit) {
        client.events.collect { e ->
            when (e) {
                is BleEvent.Error -> message = e.message
                BleEvent.Disconnected -> message = "已断开连接"
            }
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

    // 页面打开即演示扫描;收集回包(按模拟 ACK 的状态字节解读成败)
    LaunchedEffect(Unit) {
        startScan()
        client.incoming.collect { ack ->
            val hex = HexCodec.toHex(ack)
            val verdict = when {
                ack.size >= 8 && ack[6] == 0x06.toByte() && ack[7] == 0x01.toByte() -> " · 成功"
                ack.size >= 8 && ack[6] == 0x06.toByte() && ack[7] == 0x00.toByte() -> " · 失败"
                else -> ""
            }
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

        // 连接卡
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
                    Text("● $label", fontSize = 13.sp, color = color, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (scanning) "扫描中…" else "停止扫描",
                        fontSize = 11.sp,
                        color = Mut,
                        modifier = Modifier.padding(horizontal = 8.dp).clickable {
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
                    Text("正在搜索小牛车机蓝牙(NIU Link / NIU Link+,后缀随车不同)…", fontSize = 12.sp, color = Mut)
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
            }
        }
        Spacer(Modifier.height(10.dp))

        // 调压卡
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("控制器协议", fontSize = 12.sp, color = Mut)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NiuProtocolFamily.entries.forEach { f ->
                        val selected = f == family
                        OutlinedButton(
                            onClick = { family = f },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (selected) Acc else Mut,
                                containerColor = if (selected) Acc.copy(alpha = 0.08f) else Color.Transparent,
                            ),
                            border = BorderStroke(1.dp, if (selected) Acc else Color(0x1AFFFFFF)),
                        ) { Text(f.label, fontSize = 12.5.sp) }
                    }
                }
                // 协议族常见车型提示(社区资料,拿不准就两边都试)
                Text(
                    if (family == NiuProtocolFamily.RS485)
                        "常见:小牛原厂车机(U1 / U+ / N1S / MQi / MQi2 / NQi 系列总线为 485)"
                    else
                        "常见:改装一线通控制器的车辆(远驱 / 速牛等通用电摩控)",
                    fontSize = 10.sp,
                    color = Dim,
                    lineHeight = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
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
                            enabled = connState == BleConnState.SERVICE_DISCOVERED,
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
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, fontSize = 11.5.sp, color = Warn)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // 其他功能卡
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("其他功能", fontSize = 12.sp, color = Mut)
                Spacer(Modifier.height(6.dp))
                Text("一线通 · 限速 / 仪表 / 报警", fontSize = 11.sp, color = Dim)
                Spacer(Modifier.height(4.dp))
                ExtraCommand.entries.chunked(2).forEach { rowCmds ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowCmds.forEach { cmd ->
                            OutlinedButton(
                                onClick = {
                                    pending = PendingSend(
                                        title = "发送「${cmd.label}」?",
                                        protocol = "一线通",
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
        }
        Spacer(Modifier.height(10.dp))

        // 日志卡
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("收发日志", fontSize = 12.sp, color = Mut)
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
                                    // 测试模式:点日志回填原始帧到自定义发送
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
        }
        Spacer(Modifier.height(10.dp))

        // 测试模式卡(里程碑2 稳定后可整体关闭)
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Warn.copy(alpha = 0.35f)),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("测试模式(兼容入口)", fontSize = 12.sp, color = Warn)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = advanced, onCheckedChange = { advanced = it })
                }
                if (advanced) {
                    Text(
                        "识别不了/发不进去时的手动兜底;稳定后可关闭本面板。",
                        fontSize = 10.5.sp, color = Dim,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("扫描过滤(留空=显示全部设备手动选;NIU=智能识别)", fontSize = 11.sp, color = Mut)
                    OutlinedTextField(
                        value = filterKeyword.value,
                        onValueChange = { filterKeyword.value = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Txt),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "改完点上方「停止扫描」再扫一次生效",
                        fontSize = 10.sp, color = Dim,
                    )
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
                            enabled = connState == BleConnState.SERVICE_DISCOVERED && customHex.isNotBlank(),
                        ) { Text("发送", fontSize = 12.sp) }
                    }
                    if (customMsg.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(customMsg, fontSize = 10.5.sp, color = Warn)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("指令库快填(点击回填到输入框)", fontSize = 11.sp, color = Mut)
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
                            Text("验证连接异常时的页面表现", fontSize = 10.sp, color = Dim)
                        }
                        Switch(checked = injectConnFail, onCheckedChange = { injectConnFail = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("模拟写入失败", fontSize = 11.5.sp, color = Mut)
                            Text("验证发送失败提示与重发流程", fontSize = 10.sp, color = Dim)
                        }
                        Switch(checked = injectWriteFail, onCheckedChange = { injectWriteFail = it })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("日志条目可点击,原始帧会回填到自定义 HEX 输入框。", fontSize = 10.sp, color = Dim)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "使用说明:① 先在小牛官方 APP 里断开车机蓝牙,再用本页连接(否则连不上);" +
                "② 真实车机收发是分开的特征,里程碑2 会按特征属性自动识别,识别不到就多点几次;" +
                "③ 指令帧已按公开教程逐字节钉死并有单测守护。⚠ 切档前务必确认电池实际电压," +
                "不匹配可能烧毁控制器;解除限速请遵守当地法规。",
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
                            "3. 服务就绪后,选协议(一线通 / 485),点电压档确认发送;\n" +
                            "4. 收发日志里看到 ↓ 回包即为指令已送达。\n\n" +
                        "【安全警告】\n" +
                            "· 电池实际电压必须与目标档位一致,48V 电池切 72V 档会烧毁控制器/电机;\n" +
                            "· 车辆静止、电门关闭状态下操作;\n" +
                            "· 解除限速可能违反当地法规,请仅在合规场地使用。\n\n" +
                        "【发不进去怎么办】\n" +
                            "· 打开底部「测试模式」:调重发次数(如 3 次/间隔 300ms)、" +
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
