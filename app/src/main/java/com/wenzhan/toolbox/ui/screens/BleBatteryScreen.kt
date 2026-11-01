package com.wenzhan.toolbox.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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

/** 品牌识别：编号前缀 HBB=小哈，其余按智霸（智霸展示在前）。 */
private fun brandOf(code: String): String = if (code.startsWith("HBB")) "小哈" else "智霸"

/** 编号脱敏（仅 UI 展示；日志保留全量供分析）：前 3 + **** + 后 3。 */
private fun maskCode(code: String): String = when {
    code.length <= 6 -> code.take(2) + "****"
    else -> code.take(3) + "****" + code.takeLast(3)
}

/** 蓝牙电显（内测 demo）：BLE 广播读智霸/小哈系电池电量，无连接、按设备名解析。 */
@Composable
fun BleBatteryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scanner = remember { BatteryBleScanner(context) }
    val scanning by scanner.scanning.collectAsState()

    // 原始缓冲：扫描回调只写这里（不触发重组）；渲染走下方节流快照，避免列表闪烁
    val radios = remember { mutableMapOf<String, BatteryBleScanner.RadioEvent>() }
    var snapshot by remember { mutableStateOf<Map<String, BatteryBleScanner.RadioEvent>>(emptyMap()) }
    var codes by remember { mutableStateOf(loadCodes()) }
    var codeInput by remember { mutableStateOf("") }
    var socFilterText by remember { mutableStateOf("") }
    var unboundExpanded by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("点「开始扫描」即可看到附近所有电池的实时电量。") }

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
        message = "已绑定 ${maskCode(c)}"
        if (!scanning) toggleScan()
    }

    fun unbind(c: String) {
        codes = codes - c
        saveCodes(codes)
        BatteryBleLog.i("UNBIND", "解绑编号 code=$c")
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
        BatteryBleLog.i("PAGE_OPEN", "进入蓝牙电显页")
        onDispose {
            scanner.stop()
            BatteryBleLog.i("PAGE_CLOSE", "离开页面,停止扫描")
        }
    }

    // 电池广播分类：已绑定 / 未绑定（按品牌排序：智霸在前，信号强的在前）
    val socFilter = socFilterText.toIntOrNull()
    val batteryEvents = snapshot.values.filter { it.code != null && it.soc != null }
    val bound = batteryEvents.filter { codes.contains(it.code!!.uppercase()) }
    val unbound = batteryEvents
        .filter { !codes.contains(it.code!!.uppercase()) }
        .filter { socFilter == null || it.soc == socFilter }
        .sortedWith(compareBy({ -(it.soc ?: 0) }, { if (brandOf(it.code!!) == "智霸") 0 else 1 }, { it.code!! }))
        .distinctBy { it.code } // 同一电池可能多个广播源（MAC 变化），按编号去重取最强信号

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
            Button(onClick = { toggleScan() }) {
                Text(if (scanning) "停止扫描" else "开始扫描")
            }
            Spacer(Modifier.width(12.dp))
            if (scanning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Acc)
                Spacer(Modifier.width(8.dp))
                Text("扫描中 · 附近电池 ${unbound.size + bound.size} 块", fontSize = 11.5.sp, color = Mut)
            } else {
                Text("未扫描", fontSize = 11.5.sp, color = Dim)
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(message, fontSize = 11.5.sp, color = Acc, lineHeight = 15.sp)
        }
        Spacer(Modifier.height(12.dp))

        // ===== 已绑定电池（大卡：核心展示，不折叠）=====
        SectionLabel("已绑定电池")
        if (codes.isEmpty()) {
            Text("暂无绑定，扫描后在下方列表点「绑定」即可", color = Dim, fontSize = 11.5.sp)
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
                            Text(brandOf(c), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Acc)
                            Spacer(Modifier.width(6.dp))
                            Text(maskCode(c), fontSize = 12.sp, color = Mut)
                        }
                        Spacer(Modifier.height(6.dp))
                        if (ev != null) {
                            Text(
                                "${ev.mac} · ${ev.rssi}dBm · ${TIME_FMT.format(Date())}",
                                fontSize = 10.5.sp, color = Mut,
                            )
                        } else {
                            Text("尚未扫描到该电池广播", fontSize = 10.5.sp, color = Dim)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("解绑", fontSize = 11.sp, color = Dim, modifier = Modifier.clickable { unbind(c) })
                    }
                    if (soc != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "$soc",
                                fontSize = 64.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    soc < 20 -> Color(0xFFC0392F)
                                    soc <= 30 -> Color(0xFFB26A00)
                                    else -> Acc
                                },
                                lineHeight = 56.sp,
                            )
                            Text("%", fontSize = 18.sp, color = Mut, modifier = Modifier.padding(bottom = 12.dp, start = 2.dp))
                        }
                    } else {
                        Text("--%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Dim)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // ===== 未绑定电池（紧凑 + 可折叠）=====
        Row(
            Modifier.fillMaxWidth().clickable { unboundExpanded = !unboundExpanded }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("附近的电池（未绑定）", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("${unbound.size} 块", color = Dim, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            Text(if (unboundExpanded) "▴ 收起" else "▾ 展开", color = Mut, fontSize = 11.sp)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedVisibility(visible = unboundExpanded, enter = androidx.compose.animation.expandVertically(animationSpec = tween(220)), exit = androidx.compose.animation.shrinkVertically(animationSpec = tween(220))) {
            OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    if (unbound.isEmpty()) {
                        Text(
                            if (scanning) "暂未发现附近电池广播…" else "未在扫描。点上方「开始扫描」",
                            color = Mut, fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    unbound.forEach { ev ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(brandOf(ev.code!!), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Acc)
                                    Spacer(Modifier.width(6.dp))
                                    Text(maskCode(ev.code!!), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Txt)
                                }
                                Text("${ev.mac} · ${ev.rssi}dBm · ${TIME_FMT.format(Date())}", fontSize = 10.sp, color = Mut)
                            }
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
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = { bindCode(ev.code!!) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
                                Text("绑定", fontSize = 11.sp)
                            }
                        }
                        if (ev != unbound.last()) HorizontalDivider(color = Line)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // ===== 电量筛选（快速找自己的电池）=====
        SectionLabel("按电量筛选未绑定", "看到某块电池当前电量时输入（如 79），列表只显示匹配的；几分钟后电量变了再换新数字，两轮都命中的就是你的电池。")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            OutlinedTextField(
                value = socFilterText,
                onValueChange = { socFilterText = it.filter(Char::isDigit).take(3).let { t -> t.toIntOrNull()?.let { v -> if (v > 100) "100" else t } ?: t } },
                label = { Text("电量 0-100（留空显示全部）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(14.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        // ---- 日志（内测全量）----
        SectionLabel("诊断日志", "自动记录每条广播、解析结果与异常；导出 txt 发给开发者用于优化识别，日志里的编号是完整的不脱敏。")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.padding(12.dp)) {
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
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SectionLabel(text: String, info: String? = null) {
    Row(verticalAlignment = Alignment.Top) {
        Text(text, color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (info != null) {
            Spacer(Modifier.width(6.dp))
            InfoDot(info)
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** 问号说明点：点击展开/收起解释文字（替代页面上的长段描述）。 */
@Composable
private fun InfoDot(text: String) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(
            "?",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Mut,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .size(16.dp)
                .background(Line, CircleShape)
                .clickable { open = !open }
                .wrapContentSize(Alignment.Center),
        )
        androidx.compose.animation.AnimatedVisibility(
            visible = open,
            enter = androidx.compose.animation.expandVertically(animationSpec = tween(180)),
            exit = androidx.compose.animation.shrinkVertically(animationSpec = tween(180)),
        ) {
            Text(
                text,
                color = Mut,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .background(Line, RoundedCornerShape(8.dp))
                    .padding(8.dp)
                    .width(260.dp),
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
