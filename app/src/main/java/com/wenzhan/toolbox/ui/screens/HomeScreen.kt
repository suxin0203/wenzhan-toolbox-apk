package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import com.wenzhan.toolbox.BuildConfig
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.core.remote.RemoteConfigClient
import com.wenzhan.toolbox.core.remote.RemoteConfigRepository
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bg
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.CardBg2
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.isDarkTheme
import java.util.concurrent.TimeUnit

// 会话级已弹公告 id：进程存活期间保持（切 tab 重建 composition 不丢失），冷启动重置
private var sessionShownPopupId: String? = null

// 会话级升级弹窗标记：每次冷启动（新进程）都重新弹升级提醒
private var sessionUpgradeShown = false

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenDetail: () -> Unit, onOpenAccount: () -> Unit = {}, onOpenNiu: () -> Unit = {}, onOpenWidget: () -> Unit = {}) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    val remoteState by RemoteConfigRepository.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    // 远程配置消费
    val cfg = remoteState.config
    val disabled = cfg != null && !cfg.appEnabled

    // 升级判定：远程 versionName 大于本地就提示；「稍后」只在本会话内不再弹，每次冷启动都重新提醒
    var activeUpgrade by remember { mutableStateOf<RemoteConfigClient.UpdateInfo?>(null) }
    val upgradeCandidate = cfg?.update?.takeIf {
        it.versionName.isNotEmpty() &&
            RemoteConfigClient.shouldUpgrade(it.versionName, BuildConfig.VERSION_NAME)
    }
        // 断网兜底:持久化的强制更新(此前任一次在线拉到过)断网时继续弹,无法绕过
        ?: AppStore.forcedUpdateJson?.let { RemoteConfigClient.parseUpdate(it) }
            ?.takeIf { it.forceUpdate && RemoteConfigClient.shouldUpgrade(it.versionName, BuildConfig.VERSION_NAME) }
    /* v0.8.x 升级改走 GitHub 内嵌更新（UpdateManager），mock 升级弹窗暂隐藏，代码保留备查
    LaunchedEffect(upgradeCandidate) {
        if (upgradeCandidate != null && !sessionUpgradeShown) {
            sessionUpgradeShown = true
            activeUpgrade = upgradeCandidate
        }
    }
    */

    // 公告「知道了」：响应式记录已读 id（同时持久化），弹窗立即消失
    var ackedPopupId by remember { mutableStateOf(AppStore.lastPopupId) }
    // 当前显示的公告弹窗：与「是否该弹」判定解耦，点按钮/点外部才关闭
    var activePopup by remember { mutableStateOf<RemoteConfigClient.PopupInfo?>(null) }
    // 未登录就地弹登录框（不再跳设置页）
    var showSmsLogin by remember { mutableStateOf(false) }
    var showTokenLogin by remember { mutableStateOf(false) }

    // v0.7.1 电池页双模式:smart=智霸联网 / ble=蓝牙电显(原独立 tab 并入,切换入口在顶栏)
    var mode by remember { mutableStateOf(AppStore.batteryPageMode) }
    fun switchMode(m: String) {
        mode = m
        AppStore.batteryPageMode = m
    }

    LaunchedEffect(Unit) {
        RemoteConfigRepository.refreshAsync()
        if (BatteryRepository.state.value.snapshot == null &&
            BatteryRepository.state.value.error == null &&
            !BatteryRepository.state.value.expired
        ) BatteryRepository.refresh()
    }

    // v0.8.x 充电模式：充电中每 60 秒静默刷新（预计充满时刻不越放越旧）；仅页面在前台(STARTED)时跑，离开即停
    val lifecycleOwner = LocalLifecycleOwner.current
    val chargingNow = state.snapshot?.isCharging() == true
    LaunchedEffect(chargingNow, lifecycleOwner) {
        if (!chargingNow) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(60_000)
                BatteryRepository.refresh(silent = true)
            }
        }
    }

    // 公告触发判定：新 id + 未已读 + 本会话未弹过 → 打开弹窗（本会话只弹一次，切 tab 不重复）
    LaunchedEffect(cfg) {
        val p = cfg?.popup
        if (p != null && p.enabled && p.id.isNotEmpty() &&
            p.id != ackedPopupId && p.id != sessionShownPopupId
        ) {
            sessionShownPopupId = p.id
            activePopup = p
        }
    }

    // v0.7.1 蓝牙模式:整页换成蓝牙电显内容(自带滚动);下拉刷新/远程禁用/登录引导仅智霸模式
    // v0.8.2 方案 B：顶部「智霸电池 / 蓝牙电池」来源切换 + 固定底部「小牛调压 / 桌面小组件」
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        HomeTopBar(mode = mode, onOpenAccount = onOpenAccount)
        SourceSwitch(mode = mode, onSelect = { switchMode(it) })
        Box(Modifier.weight(1f)) {
            if (mode == "ble") {
                BleBatteryContent()
            } else {
                PullToRefreshBox(
                    isRefreshing = state.loading,
                    onRefresh = { BatteryRepository.refresh() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(top = 8.dp, bottom = 12.dp)
                    ) {

            if (disabled) {
                // 远程禁用：整页替换为禁用视图
                OutlinedCard(colors = CardDefaults.cardColors(containerColor = Bad.copy(alpha = 0.12f)), shape = RoundedCornerShape(16.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🚫", fontSize = 40.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("软件已被停用", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            cfg?.disabledMessage?.ifBlank { "该版本已停止服务" } ?: "该版本已停止服务",
                            color = Mut, fontSize = 13.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { RemoteConfigRepository.refreshAsync() }) { Text("重试") }
                    }
                }
            } else {
            // 未登录（首次打开/token 失效被清）：整块替换为登录引导，不露空数据（减法）
            val notLoggedIn = state.expired || state.error == "未登录"
            val noSn = !notLoggedIn && state.error == "未设置电池 SN"
            if (notLoggedIn || noSn) {
                OutlinedCard(
                    colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // v0.7.1 二轮反馈:emoji 换单色自绘电池图标,与整体简约风一致
                        Icon(
                            com.wenzhan.toolbox.ui.icons.RoundedBattery,
                            contentDescription = null,
                            tint = Acc,
                            modifier = Modifier.size(52.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (notLoggedIn) "登录电池账户" else "填写电池编号",
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Txt
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "⚠ 仅支持「智霸锂电」联网电池，其他品牌查询不到数据",
                            color = Mut, fontSize = 12.sp, lineHeight = 17.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        // v0.8.0 老设备免编号:本机已绑定编号时不再展示编号输入,直接短信登录
                        val hasBoundSn = AppStore.batterySn.length == SN_LENGTH
                        if (notLoggedIn && hasBoundSn) {
                            Text(
                                "已绑定 ${AppStore.batterySn.take(3)}****${AppStore.batterySn.takeLast(3)}，无需再填",
                                color = Mut, fontSize = 12.5.sp, lineHeight = 17.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { showSmsLogin = true },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("短信登录") }
                        } else {
                        // v0.7.2 编号前置(防滥用验证码):14 位校验通过才开放短信登录
                        var snInput by remember { mutableStateOf(if (AppStore.batterySn.length == SN_LENGTH) AppStore.batterySn else "") }
                        val snOk = snInput.length == SN_LENGTH
                        OutlinedTextField(
                            value = snInput,
                            onValueChange = { raw ->
                                val v = raw.uppercase().filter { it in 'A'..'Z' || it.isDigit() }.take(SN_LENGTH)
                                snInput = v  // 仅入内存;下方按钮点击时才持久化
                            },
                            label = { Text("电池编号（14 位）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                AppStore.batterySn = snInput
                                if (notLoggedIn) showSmsLogin = true else BatteryRepository.refresh()
                            },
                            enabled = snOk,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                when {
                                    !snOk -> "请填写 14 位编号"
                                    notLoggedIn -> "下一步 · 短信登录"
                                    else -> "保存并刷新"
                                }
                            )
                        }
                        }
                    }
                }
            } else {
                state.error?.let {
                    Text("刷新失败：$it", color = Warn, fontSize = 13.5.sp, modifier = Modifier.padding(vertical = 6.dp))
                }

            val snap = state.snapshot
            val pct = snap?.volume ?: 0

            OutlinedCard(
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp)
            ) {
                // v0.8.0 电池卡收窄内边距:给圆环腾宽度(屏宽-页边距32-卡内边距16)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        FreshnessChip(snap)
                        Text("72V · 20 串", color = Mut, fontSize = 13.5.sp)
                    }
                    if (snap == null) {
                        // 首次无数据：骨架占位(圆环同款修饰)
                        // v0.8.0 圆环以屏宽为准(fillMaxWidth+1:1),数字随直径缩放,两侧仅留页边距
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().aspectRatio(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val d = maxWidth.value
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .border(4.dp, Dim.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("--", fontSize = (d * 0.38f).sp, fontWeight = FontWeight.Bold, color = Dim)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Box(Modifier.height(7.dp).width(7.dp).background(Mut, CircleShape))
                            Text("  ${if (state.loading) "正在获取电池数据…" else "尚未刷新，下拉可刷新"}",
                                fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (state.loading) Txt else Mut)
                        }
                    } else {
                        // v0.8.x 充电模式：电流>0 时电池卡切换为十格电池 + 充电参数（F1 定稿），非充电态保持原圆环；Crossfade 过渡不硬跳
                        // 注意：Crossfade 内部是 Box（叠加淡入淡出），多行内容必须自己包 Column，否则会叠画
                        Crossfade(targetState = snap.isCharging(), label = "chargeMode") { isCharging ->
                        Column(Modifier.fillMaxWidth()) {
                        if (isCharging) {
                            ChargeFocusCard(snap)
                        } else {
                        val pctColor = when {
                            pct < 20 -> Bad
                            pct <= 30 -> Warn
                            else -> Acc
                        }
                        // 谷歌风格：首次入场数字逐渐缩小落位
                        val pctIntro = remember { androidx.compose.animation.core.Animatable(1.45f) }
                        LaunchedEffect(Unit) {
                            pctIntro.animateTo(
                                1f,
                                androidx.compose.animation.core.spring(
                                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                                ),
                            )
                        }
                        // v0.7.2 三轮反馈:数字改黄色(醒目)+加大占满圆留小缝;圆环淡化做衬(阈值色相不变,低电量仍红环警示)
                        // v0.8.0 圆环以屏宽为准:fillMaxWidth+1:1 比例,直径≈可用宽度,数字/百分号随直径缩放更醒目
                        val numColor = if (isDarkTheme()) Color(0xFFF5C34D) else Color(0xFFC88A00)
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().aspectRatio(1f).scale(pctIntro.value),
                            contentAlignment = Alignment.Center,
                        ) {
                            val d = maxWidth.value
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .border(4.dp, pctColor.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    // 三位数(100)自动缩档防溢出圆环
                                    val numScale = if (pct >= 100) 0.42f else 0.55f
                                    Text("$pct", fontSize = (d * numScale).sp, fontWeight = FontWeight.Bold, color = numColor, lineHeight = (d * numScale).sp)
                                    Text("%", fontSize = (d * 0.14f).sp, fontWeight = FontWeight.Bold, color = numColor.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = (d * 0.12f).dp, start = 3.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        StatusLine(snap)
                        }
                        }
                        } // Column in Crossfade
                    }
                }
            }

            // 充电模式下骑行视角的三张重点卡 + 轻文本行隐藏（参数已并入充电卡，骑行参数弱化为一行灰字）
            val charging = snap?.isCharging() == true

            Spacer(Modifier.height(14.dp))

            if (!charging) {
            // 第二级：三张重点卡（温度档位：三元锂 45°C 充电上限 / 60°C 告警；压差 0.1V 红线）
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                val temp = snap?.let { BatteryFormat.tempC(it.temp).toDoubleOrNull() }
                val tempColor = when {
                    temp == null -> null
                    temp >= 60 -> Bad
                    temp >= 45 -> Warn
                    else -> Acc
                }
                KeyCard(Modifier.weight(1f), temp, 0, "°C", "电芯温度", tempColor)
                val diff = snap?.diffMv?.toDouble()
                KeyCard(
                    Modifier.weight(1f),
                    diff,
                    0, "mV", "单体压差",
                    stateColor = if (diff == null) null else when {
                        diff < 20 -> Acc
                        diff < 100 -> Warn
                        else -> Bad
                    }
                )
                val voltNum = snap?.let { BatteryFormat.voltageV(it.voltage).toDoubleOrNull() }
                KeyCard(Modifier.weight(1f), voltNum, 0, "V", "总电压", Acc) // 总电压统一主题色
            }

            // 第三级合并为一行轻文本，不再用卡片
            Spacer(Modifier.height(12.dp))
            // v0.8.0 修复:数值与单位基线对齐、同字号(原数字 11.5 比标签 13 还小,居中对齐显飘)
            Row(Modifier.padding(horizontal = 4.dp)) {
                Text("电流 ", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                if (snap == null) {
                    Text("--A · SOH --% · 循环 -- 次 · 容量 --Ah", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                } else {
                    AnimatedNumText(BatteryFormat.currentANum(snap.current).let { if (it.isNaN()) 0.0 else it }, 1, 13.sp, FontWeight.SemiBold, Txt, modifier = Modifier.alignByBaseline())
                    Text("A · SOH ", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                    AnimatedNumText((snap.soh.toDoubleOrNull() ?: 0.0), 0, 13.sp, FontWeight.SemiBold, Txt, modifier = Modifier.alignByBaseline())
                    Text("% · 循环 ", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                    AnimatedNumText((snap.cycle.toDoubleOrNull() ?: 0.0), 0, 13.sp, FontWeight.SemiBold, Txt, modifier = Modifier.alignByBaseline())
                    Text(" 次 · 容量 ", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                    AnimatedNumText((BatteryFormat.capacityAh(snap.capacity).toDoubleOrNull() ?: 0.0), 0, 13.sp, FontWeight.SemiBold, Txt, modifier = Modifier.alignByBaseline())
                    Text("Ah", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                }
            }
            } // !charging

            Spacer(Modifier.height(14.dp))
            Button(onClick = onOpenDetail, modifier = Modifier.fillMaxWidth()) {
                Text("详细信息")
            }
            Spacer(Modifier.height(16.dp))
            }
            }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(Bg)) {
            HorizontalDivider(color = Line)
            HomeFooter(onOpenNiu = onOpenNiu, onOpenWidget = onOpenWidget, modifier = Modifier.padding(top = 8.dp, bottom = 88.dp))
        }
    }

    /* v0.8.x mock 升级弹窗暂隐藏（升级改走 GitHub 内嵌更新）；mock 通道代码保留备查
    // 远程升级弹窗：稍后/点外部只关闭，下次冷启动重新提醒（真正升级后版本名追上即不再弹）
    activeUpgrade?.let { u ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        fun close() { activeUpgrade = null }
        AlertDialog(
            onDismissRequest = { if (!u.forceUpdate) close() },
            // 强制升级：返回键/点外部均不可关闭
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = !u.forceUpdate,
                dismissOnClickOutside = !u.forceUpdate
            ),
            title = { Text("发现新版本 ${u.versionName}") },
            text = {
                Column {
                    if (u.updateLog.isNotBlank()) Text(u.updateLog, fontSize = 13.sp, lineHeight = 19.sp)
                    if (u.downloadUrl.isBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text("（下载地址未配置）", fontSize = 12.5.sp, color = Mut)
                    }
                }
            },
            confirmButton = {
                if (u.downloadUrl.isNotBlank()) {
                    TextButton(onClick = {
                        runCatching {
                            ctx.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.downloadUrl))
                            )
                        }
                        // 强制升级:点下载后弹窗保持(否则点跳转即绕过);非强制才关闭
                        if (!u.forceUpdate) close()
                    }) { Text("立即升级") }
                }
                // 强制升级但未配下载地址:保留"重试"按钮维持弹窗不消失
                if (u.forceUpdate && u.downloadUrl.isBlank()) {
                    TextButton(onClick = { }) { Text("重试") }
                }
            },
            dismissButton = {
                if (!u.forceUpdate) {
                    TextButton(onClick = { close() }) { Text("稍后") }
                }
            }
        )
    }

    */

    // v0.8.x 应用内更新：启动静默检查 GitHub Releases，发现新版弹出内嵌更新面板（设置页同款）
    val updateState by com.wenzhan.toolbox.core.update.UpdateManager.state.collectAsStateWithLifecycle()
    var autoUpdateDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { com.wenzhan.toolbox.core.update.UpdateManager.check() }
    val ctxForUpdate = androidx.compose.ui.platform.LocalContext.current

    // v0.8.x 强制更新规则:第二位数更大(minor)必须更新——不可关闭,直至完成安装;patch 更新可稍后
    val activeUpdate = updateState.let { it as? com.wenzhan.toolbox.core.update.UpdateManager.State.Available }
    val updateInFlight = updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.Downloading ||
        updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.DownloadFailed ||
        updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.InstallReady
    val updateForced = activeUpdate?.forceUpdate == true
    val showUpdateDialog = activeUpdate != null && (updateForced || !autoUpdateDismissed || updateInFlight)
    if (showUpdateDialog) {
        val av = activeUpdate
        AlertDialog(
            onDismissRequest = { if (!updateForced) autoUpdateDismissed = true },
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = !updateForced,
                dismissOnClickOutside = !updateForced,
            ),
            title = {
                Text(
                    (if (updateForced) "必须更新 " else "发现新版本 ") +
                        (av?.let { "v" + it.versionName } ?: "更新进行中"),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                UpdateStateContent(
                    state = updateState,
                    onCheck = { com.wenzhan.toolbox.core.update.UpdateManager.check() },
                    onDownload = { com.wenzhan.toolbox.core.update.UpdateManager.download(ctxForUpdate) },
                    onRetryDownload = { com.wenzhan.toolbox.core.update.UpdateManager.retryDownload(ctxForUpdate) },
                    onInstall = { com.wenzhan.toolbox.core.update.UpdateManager.install(ctxForUpdate) },
                )
            },
            confirmButton = {},
            dismissButton = {
                if (!updateForced) {
                    TextButton(onClick = { autoUpdateDismissed = true }) { Text("稍后") }
                }
            },
        )
    }

    if (showSmsLogin) {
        SmsLoginDialog(
            onDismiss = { showSmsLogin = false },
            onLoginSuccess = { showSmsLogin = false },
            onSwitchToToken = { showSmsLogin = false; showTokenLogin = true },
        )
    }
    if (showTokenLogin) {
        TokenLoginDialog(
            onDismiss = { showTokenLogin = false },
            onSwitchToSms = { showTokenLogin = false; showSmsLogin = true },
        )
    }

    // 远程公告弹窗：once=true 点过记录不再弹（跨启动）；once=false 每次启动弹一次
    activePopup?.let { p ->
        fun ack() {
            if (p.once) {
                AppStore.lastPopupId = p.id
                ackedPopupId = p.id
            }
            activePopup = null
        }
        AlertDialog(
            onDismissRequest = { ack() },
            title = { Text(p.title.ifEmpty { "公告" }) },
            text = { Text(p.content) },
            confirmButton = {
                TextButton(onClick = { ack() }) { Text(p.buttonText) }
            }
        )
    }
}

@Composable
private fun HomeTopBar(mode: String, onOpenAccount: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("电池", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Txt)
            // 编号未设置时不显示（新装 APP 不预置任何真实编号）；掩码显示防旁观泄露
            if (mode == "smart" && AppStore.batterySn.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    AppStore.batterySn.take(3) + "****" + AppStore.batterySn.takeLast(3),
                    color = Mut,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(Txt.copy(alpha = 0.06f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mode == "ble") {
                Text(
                    "内测",
                    fontSize = 11.5.sp,
                    color = Warn,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Warn.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier
                    .size(34.dp)
                    .background(CardBg, CircleShape)
                    .clickable(onClick = onOpenAccount),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Person, contentDescription = "智霸账户", tint = Txt, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** v0.8.2 来源切换：智霸电池（云端）/ 蓝牙电池（本地），取代原顶栏「⇄ 蓝牙」模式按钮。 */
@Composable
private fun SourceSwitch(mode: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp)
            .background(CardBg, RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf("smart" to "智霸电池", "ble" to "蓝牙电池").forEach { (m, label) ->
            val on = mode == m
            Box(
                Modifier.weight(1f).height(34.dp)
                    .background(if (on) Acc.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(11.dp))
                    .clickable { onSelect(m) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) Acc else Mut,
                )
            }
        }
    }
}

/** 固定在底栏上方的两个入口：小牛调压 / 桌面小组件。 */
@Composable
private fun HomeFooter(onOpenNiu: () -> Unit, onOpenWidget: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FooterRow("小牛调压", "蓝牙连车机 · 48 / 60 / 72V", onOpenNiu)
        FooterRow("桌面小组件", "4×2 · 充电时显示功率 / 电流 / 电压", onOpenWidget)
    }
}

@Composable
private fun FooterRow(title: String, sub: String, onClick: () -> Unit) {
    OutlinedCard(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Line),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                Text(sub, fontSize = 11.5.sp, color = Mut, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Dim, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FreshnessChip(snap: BatteryRepository.Snapshot?) {
    if (snap == null) {
        Pill("未刷新", color = Mut, filled = false)
        return
    }
    if (snap.reportTime == 0L) {
        Pill("上报时间未知", color = Warn)
        return
    }
    val ageMin = TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - snap.reportTime)
    when {
        ageMin <= 5 -> Pill("在线 · $ageMin 分钟前上报", color = Acc)
        ageMin <= 30 -> Pill("$ageMin 分钟前上报", color = Warn)
        else -> Pill("⚠ $ageMin 分钟未上报 · 可能过期", color = Bad)
    }
}

@Composable
private fun Pill(text: String, color: Color, filled: Boolean = true) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(if (filled) color.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

@Composable
private fun StatusLine(snap: BatteryRepository.Snapshot) {
    val pct = snap.volume
    val currentA = BatteryFormat.currentANum(snap.current)
    val charging = !currentA.isNaN() && currentA > 0
    val (main, sub, color) = when {
        pct < 20 -> Triple("低电量 · 建议先充电", "约可骑 ${(pct * 71) / 100} km", Warn)
        charging -> {
            // 充电信息：电流(官方换算) + 功率(电压×电流推导,chargePower 原始单位未确认不直接用)
            val volt = BatteryFormat.voltageV(snap.voltage).toDoubleOrNull()
            val watts = if (volt != null) (volt * currentA).toInt() else null
            Triple(
                "充电中" + if (watts != null) " · ${currentA}A · 约${watts}W" else " · ${currentA}A",
                "预计 ${snap.estimateFull} 分钟充满",
                Acc
            )
        }
        else -> Triple("静置中", "", Acc)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.height(7.dp).width(7.dp).background(color, CircleShape))
        Text("  $main", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
        if (sub.isNotEmpty()) Text("   $sub", fontSize = 12.5.sp, color = Mut)
    }
}

@Composable
private fun KeyCard(modifier: Modifier, value: Double?, decimals: Int, unit: String, label: String, stateColor: Color?) {
    OutlinedCard(modifier, colors = CardDefaults.cardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // v0.8.0 修复:数字与单位基线对齐(原 Bottom+手工偏移,不同字号看着飘)
            Row {
                if (value == null) {
                    Text("--", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Dim, modifier = Modifier.alignByBaseline())
                } else {
                    AnimatedNumText(value, decimals, 20.sp, FontWeight.Bold, stateColor ?: Txt, modifier = Modifier.alignByBaseline())
                }
                Text(unit, fontSize = 12.5.sp, color = Mut, modifier = Modifier.padding(start = 3.dp).alignByBaseline())
            }
            Text(label, fontSize = 12.sp, color = Mut)
        }
    }
}

/** 数字滚动：目标值变化时从当前值平滑渐变（首次从 0 滚起）。 */
@Composable
private fun AnimatedNumText(
    target: Double,
    decimals: Int,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) {
        anim.animateTo(
            target.toFloat(),
            androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        )
    }
    Text(
        "%.${decimals}f".format(anim.value),
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        modifier = modifier,
    )
}

// ===================== v0.8.x 充电模式（F1 定稿：十格横向电池为主视觉） =====================

/** 充电判定，与 StatusLine 同口径：换算电流 > 0。 */
private fun BatteryRepository.Snapshot.isCharging(): Boolean =
    BatteryFormat.currentANum(current).let { !it.isNaN() && it > 0 }

/** 十格电池格数（每格 10%）。 */
private const val CHARGE_SEGMENTS = 10

/** 格子状态：已充 / 正在充（底部往上充到比例） / 未充。 */
private sealed interface SegState {
    data object On : SegState
    data class Part(val fraction: Float) : SegState
    data object Off : SegState
}

/** 系统关闭动画（动画时长缩放=0）时所有动效静止，只留静态。 */
@Composable
private fun motionEnabled(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) != 0f
        }.getOrDefault(true)
    }
}

/** 充电卡主体：十格电池 → 状态行（药丸 + 放大的预计充满时刻）→ 3+2 参数 → 骑行参数灰字行。 */
@Composable
private fun ChargeFocusCard(snap: BatteryRepository.Snapshot) {
    val pct = snap.volume
    val currentA = BatteryFormat.currentANum(snap.current).let { if (it.isNaN()) 0.0 else it }
    val volt = BatteryFormat.voltageV(snap.voltage).toDoubleOrNull()
    val watts = if (volt != null) (volt * currentA).toInt() else 0
    val phase = BatteryFormat.chargePhase(pct)
    val clock = BatteryFormat.estFullClock(snap.estimateFull)
    val remain = BatteryFormat.estFullRemainText(snap.estimateFull)
    val fc = when {
        pct < 20 -> Bad
        pct <= 30 -> Warn
        else -> Acc
    }

    SegmentBattery(pct, fc)
    Spacer(Modifier.height(12.dp))

    // 状态行两列锁死不换行：左药丸（文案短、自适应宽）、右时间块（右对齐、单行）
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChargePhasePill(phase)
        Column(horizontalAlignment = Alignment.End) {
            Row {
                val hasClock = clock != null || phase == 2
                Text("预计 ", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                Text(
                    when {
                        phase == 2 -> "已充满"
                        clock != null -> clock
                        else -> "--:--"
                    },
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (hasClock) Txt else Dim,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
                if (phase != 2) Text(" 充满", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
            }
            val sub = when {
                phase == 2 -> "拔掉充电器吧"
                clock == null -> if (phase == 1) "涓流充电" else "充电中"
                phase == 1 -> "涓流充电 · 还需 $remain"
                else -> "还需 $remain"
            }
            Text(sub, fontSize = 13.sp, color = Mut, maxLines = 1)
        }
    }

    Spacer(Modifier.height(12.dp))
    ChargeParamsGrid(snap, watts, currentA, volt)

    // 充电时不骑行：骑行视角参数弱化为一行灰字
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("骑行参数", fontSize = 12.sp, color = Mut, fontWeight = FontWeight.Bold)
        Text(
            "SOH ${snap.soh}% · 循环 ${snap.cycle} 次 · 容量 ${BatteryFormat.capacityAh(snap.capacity)} Ah",
            fontSize = 12.sp,
            color = Dim,
        )
    }
}

/** 状态药丸：充电中 → ≥95% 即将充满 → 100% 实心已充满（文案短，防把时间块挤换行）。 */
@Composable
private fun ChargePhasePill(phase: Int) {
    val motion = motionEnabled()
    val transition = rememberInfiniteTransition(label = "pill")
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    val onAcc = MaterialTheme.colorScheme.onPrimary
    val done = phase == 2
    Row(
        Modifier
            .background(if (done) Acc else Acc.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Bolt,
            contentDescription = null,
            tint = if (done) onAcc else Acc,
            modifier = Modifier.size(13.dp).alpha(if (motion && !done) breath else 1f),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            when {
                done -> "已充满"
                phase == 1 -> "即将充满"
                else -> "充电中"
            },
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (done) onAcc else Acc,
            maxLines = 1,
        )
    }
}

/** 十格横向电池：已充格带从左到右的缓慢涟漪，正在充的格子底部往上充到当前比例；百分比嵌在电池里。 */
@Composable
private fun SegmentBattery(pct: Int, fc: Color) {
    val motion = motionEnabled()
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(100.dp)
                .border(3.dp, Txt.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .background(Txt.copy(alpha = 0.05f), RoundedCornerShape(22.dp))
                .padding(7.dp)
        ) {
            val innerW = maxWidth
            // 一个无限动画源带 10 路错峰涟漪 + 1 路呼吸（调用顺序固定，重组稳定）
            val transition = rememberInfiniteTransition(label = "seg")
            val ripples = List(CHARGE_SEGMENTS) { i ->
                transition.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.74f,
                    animationSpec = infiniteRepeatable(
                        tween(1500, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse,
                        initialStartOffset = StartOffset(i * 90),
                    ),
                    label = "seg$i",
                )
            }
            val breath = transition.animateFloat(
                initialValue = 1f,
                targetValue = 0.6f,
                animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
                label = "breath",
            )
            val step = 100 / CHARGE_SEGMENTS
            val full = pct / step
            val frac = (pct % step).toFloat() / step
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until CHARGE_SEGMENTS) {
                    val st: SegState = when {
                        i < full -> SegState.On
                        i == full && frac > 0f -> SegState.Part(frac)
                        else -> SegState.Off
                    }
                    Segment(
                        st, fc,
                        ripple = if (motion) ripples[i].value else 1f,
                        breath = if (motion) breath.value else 1f,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            // 百分比嵌在电池里：默认紧跟已充区右侧的空白区；≥70% 空白区放不下时翻进已充区靠右 + 描边抠底（B 定稿）
            val flipped = pct >= 70
            if (flipped) {
                Box(Modifier.fillMaxSize().padding(end = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    PctLabel(pct, outlined = true)
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .offset(x = innerW * pct / 100f + 18.dp)
                            .align(Alignment.CenterStart)
                    ) { PctLabel(pct, outlined = false) }
                }
            }
        }
        // 极耳
        Box(
            Modifier
                .width(12.dp)
                .height(48.dp)
                .background(Txt.copy(alpha = 0.6f), RoundedCornerShape(0.dp, 8.dp, 8.dp, 0.dp))
        )
    }
}

@Composable
private fun Segment(st: SegState, fc: Color, ripple: Float, breath: Float, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    when (st) {
        SegState.Off -> Box(modifier.background(Txt.copy(alpha = 0.07f), shape))
        SegState.On -> Box(modifier.background(fc.copy(alpha = ripple), shape))
        is SegState.Part -> Box(modifier.background(Txt.copy(alpha = 0.07f), shape)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(st.fraction)
                    .align(Alignment.BottomCenter)
                    .background(fc.copy(alpha = breath))
            )
        }
    }
}

/**
 * 百分比标签，数字始终深色（B 定稿）。outlined=true 时先按电池内底色描一层描边再叠数字：
 * 浅色模式 = 白描边；深色模式 = 卡底色抠底（纯白描边 + 浅色字在绿色格子上会糊）。
 */
@Composable
private fun PctLabel(pct: Int, outlined: Boolean) {
    val outlineColor = if (isDarkTheme()) CardBg else Color.White
    val base = LocalTextStyle.current
    val strokeStyle = with(LocalDensity.current) {
        base.copy(drawStyle = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    @Composable
    fun layer(outline: Boolean) {
        Row {
            Text(
                "$pct",
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 36.sp,
                color = if (outline) outlineColor else Txt,
                style = if (outline) strokeStyle else base,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                "%",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (outline) outlineColor else Mut,
                style = if (outline) strokeStyle else base,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
    if (outlined) {
        Box {
            layer(true)
            layer(false)
        }
    } else {
        layer(false)
    }
}

/** 3+2 参数表：功率(一级,四位数自动缩字号) / 电流 / 电压 ‖ 电芯温度 / 单体压差；1px 分隔线。 */
@Composable
private fun ChargeParamsGrid(snap: BatteryRepository.Snapshot, watts: Int, currentA: Double, volt: Double?) {
    val temp = BatteryFormat.tempC(snap.temp).toDoubleOrNull()
    val tempColor = when {
        temp == null -> Txt
        temp >= 60 -> Bad
        temp >= 45 -> Warn
        else -> Acc
    }
    val diffColor = when {
        snap.diffMv < 20 -> Acc
        snap.diffMv < 100 -> Warn
        else -> Bad
    }
    Column(Modifier.fillMaxWidth().border(1.dp, Line, RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ParamCell("功率", watts.toFloat(), 0, "W", BatteryFormat.wattFontSizeSp(watts), Acc, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            ParamCell("电流", currentA.toFloat(), 1, "A", 22f, Txt, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            ParamCell("电压", (volt ?: 0.0).toFloat(), 0, "V", 22f, Txt, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ParamCell("电芯温度", (temp ?: 0.0).toFloat(), 0, "°C", 22f, tempColor, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            ParamCell("单体压差", snap.diffMv.toFloat(), 0, "mV", 22f, diffColor, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ParamCell(
    label: String,
    value: Float,
    decimals: Int,
    unit: String,
    sizeSp: Float,
    color: Color,
    modifier: Modifier,
) {
    Column(modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = Mut, maxLines = 1)
        Row {
            AnimatedNumText(
                value.toDouble(), decimals, sizeSp.sp, FontWeight.Bold, color,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                unit,
                fontSize = 12.sp,
                color = Mut,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 3.dp).alignByBaseline(),
            )
        }
    }
}

