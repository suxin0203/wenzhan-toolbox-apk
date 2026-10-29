package com.wenzhan.toolbox.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wenzhan.toolbox.core.blebattery.BatteryBleLog
import com.wenzhan.toolbox.core.blebattery.BatteryBleScanner
import com.wenzhan.toolbox.core.blebattery.BleBatteryParser
import com.wenzhan.toolbox.data.AppStore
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

/** 蓝牙电显（内测 demo）：通过 BLE 广播设备名（编号+SOC+三位电量）读电池电量，全程无连接。 */
@Composable
fun BleBatteryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scanner = remember { BatteryBleScanner(context) }
    val scanning by scanner.scanning.collectAsState()

    // 扫描到的全部广播：mac -> 最新事件（电池广播与非电池候选共用，按需过滤）
    val radios = remember { mutableStateMapOf<String, BatteryBleScanner.RadioEvent>() }
    // 已绑定编号集合（大写）
    var codes by remember { mutableStateOf(loadCodes()) }
    var codeInput by remember { mutableStateOf("") }
    var socInput by remember { mutableStateOf("") }
    // 反向绑定候选：mac -> 事件（输入电量时从当前 radios 过滤，多轮输入自然收敛交集）
    var candidates by remember { mutableStateOf<Map<String, BatteryBleScanner.RadioEvent>>(emptyMap()) }
    var message by remember { mutableStateOf("输入电池编号绑定；不知道编号就用「电量反查」。") }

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
            message = "权限已就绪，点「开始扫描」"
        } else {
            BatteryBleLog.e("PERMISSION", "用户拒绝蓝牙权限")
            message = "需要「附近的设备」权限才能扫描电池广播"
        }
    }

    fun ensurePerm(): Boolean {
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!ok) permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
        return ok
    }

    fun toggleScan() {
        if (scanning) {
            scanner.stop()
            message = "扫描已停止"
        } else {
            if (!ensurePerm()) return
            val err = scanner.start()
            message = err ?: "扫描中…（广播间隔几百毫秒，稍等片刻）"
        }
    }

    fun bindCode(raw: String) {
        val c = raw.trim().uppercase()
        if (c.length < 4) {
            message = "编号太短，请核对电池外壳/小程序里的唯一编号"
            return
        }
        if (codes.contains(c)) {
            message = "该编号已在绑定列表中"
            return
        }
        codes = codes + c
        saveCodes(codes)
        BatteryBleLog.i("BIND", "绑定编号 code=$c 已绑定数=${codes.size}")
        message = "已绑定 $c，扫描中匹配到广播即显示电量"
        if (!scanning) toggleScan()
    }

    fun unbind(c: String) {
        codes = codes - c
        saveCodes(codes)
        BatteryBleLog.i("UNBIND", "解绑编号 code=$c")
    }

    fun reverseBind() {
        val soc = socInput.toIntOrNull()
        if (soc == null || soc !in 0..100) {
            message = "请输入 0-100 的电量数字"
            return
        }
        val matched = radios.values
            .filter { it.soc == soc }
            .associateBy { it.mac }
        candidates = if (candidates.isEmpty()) matched else candidates.filterValues { matched.containsKey(it.mac) }
        BatteryBleLog.i("REVERSE", "电量反查 soc=$soc 候选=${candidates.keys} (本轮匹配=${matched.keys})")
        message = when {
            candidates.isEmpty() -> "没有匹配 ${soc}% 的电池广播，确认电池已开机且输入正确后重试"
            candidates.size == 1 -> "锁定 1 个候选！可点「绑定」确认；如需再验证，等电量变化后输入新电量"
            else -> "候选 ${candidates.size} 个：等几分钟后输入新的电量再点一次，交集会收敛到唯一"
        }
    }

    // 收集广播事件
    LaunchedEffect(Unit) {
        scanner.events.collect { ev ->
            radios[ev.mac] = ev
        }
    }
    LaunchedEffect(Unit) {
        scanner.errors.collect { msg ->
            message = msg
        }
    }
    DisposableEffect(Unit) {
        BatteryBleLog.i("PAGE_OPEN", "进入蓝牙电显页")
        onDispose {
            scanner.stop()
            BatteryBleLog.i("PAGE_CLOSE", "离开页面,停止扫描")
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Txt)
            }
            Text("蓝牙电显", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Txt)
            Spacer(Modifier.width(8.dp))
            Text(
                "内测",
                fontSize = 10.sp,
                color = Warn,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Warn.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))

        // ---- 扫描控制 ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { toggleScan() }, enabled = true) {
                Text(if (scanning) "停止扫描" else "开始扫描")
            }
            Spacer(Modifier.width(12.dp))
            if (scanning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Acc)
                Spacer(Modifier.width(8.dp))
                Text("扫描中 · 收到 ${radios.size} 个设备", fontSize = 11.5.sp, color = Mut)
            } else {
                Text("未扫描", fontSize = 11.5.sp, color = Dim)
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(message, fontSize = 11.5.sp, color = Acc, lineHeight = 15.sp)
        }
        Spacer(Modifier.height(12.dp))

        // ---- 已绑定电池（核心展示：大电量）----
        SectionLabel("已绑定电池")
        if (codes.isEmpty()) {
            HintCard("还没有绑定电池。知道编号就在下面输入；不知道编号用「电量反查」。")
        }
        codes.forEach { c ->
            // 该编号最新一次广播
            val ev = radios.values
                .filter { it.code?.uppercase() == c }
                .maxByOrNull { it.rssi }
            val soc = ev?.soc
            OutlinedCard(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(4.dp))
                        if (ev != null) {
                            Text(
                                "${ev.mac} · ${ev.rssi}dBm · ${TIME_FMT.format(Date())}",
                                fontSize = 10.5.sp, color = Mut,
                            )
                        } else {
                            Text("尚未扫描到该电池广播", fontSize = 10.5.sp, color = Dim)
                        }
                    }
                    // 大电量：核心展示
                    if (soc != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "$soc",
                                fontSize = 56.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    soc < 20 -> Color(0xFFC0392F)
                                    soc <= 30 -> Color(0xFFB26A00)
                                    else -> Acc
                                },
                                lineHeight = 50.sp,
                            )
                            Text("%", fontSize = 16.sp, color = Mut, modifier = Modifier.padding(bottom = 10.dp, start = 2.dp))
                        }
                    } else {
                        Text("--%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Dim)
                    }
                }
            }
        }
        if (codes.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                codes.forEach { c ->
                    OutlinedButton(onClick = { unbind(c) }, modifier = Modifier.weight(1f)) {
                        Text("解绑 $c", fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Spacer(Modifier.height(12.dp))
        // ---- 绑定：按编号 ----
        SectionLabel("绑定电池 · 按编号")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.trim().uppercase() },
                    label = { Text("电池唯一编号，如 B300DEMO00000A") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { bindCode(codeInput) }, modifier = Modifier.fillMaxWidth()) {
                    Text("绑定编号")
                }
                Text("编号在电池外壳或小程序里可查；绑定后扫描到该电池广播即显示实时电量", color = Mut, fontSize = 10.5.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        // ---- 绑定：电量反查（不知道编号）----
        SectionLabel("绑定电池 · 电量反查")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("不知道编号？看一眼电池当前电量（如仪表/APP 显示 79%），输入后开始收集候选；几分钟后电量变了再输入一次，两轮都命中的就是你的电池。", fontSize = 11.sp, color = Mut, lineHeight = 15.sp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = socInput,
                        onValueChange = { socInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("当前电量 0-100") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = { reverseBind() }) { Text("收集候选") }
                }
                if (candidates.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("候选（点「绑定」确认）", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Txt)
                    candidates.values.sortedByDescending { it.rssi }.forEach { ev ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("编号 ${ev.code}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Txt)
                                Text("${ev.mac} · ${ev.rssi}dBm · 当前 ${ev.soc}%", fontSize = 10.5.sp, color = Mut)
                            }
                            OutlinedButton(onClick = {
                                bindCode(ev.code ?: return@OutlinedButton)
                                candidates = emptyMap()
                                socInput = ""
                            }) { Text("绑定", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // ---- 日志（内测全量）----
        SectionLabel("诊断日志")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("自动记录每条广播/解析结果/异常，导出给开发者用于优化识别", color = Mut, fontSize = 10.5.sp)
                Spacer(Modifier.height(8.dp))
                Row {
                    OutlinedButton(onClick = {
                        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                        exportLauncher.launch("ble_battery_log_$ts.txt")
                    }, modifier = Modifier.weight(1f)) { Text("导出日志", fontSize = 11.5.sp) }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        BatteryBleLog.clear()
                        message = "日志已清空"
                    }, modifier = Modifier.weight(1f)) { Text("清空日志", fontSize = 11.5.sp) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun HintCard(text: String) {
    OutlinedCard(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Text(text, color = Mut, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(14.dp))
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
