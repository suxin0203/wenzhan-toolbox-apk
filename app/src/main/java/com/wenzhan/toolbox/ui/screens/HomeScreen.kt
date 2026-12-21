package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.BuildConfig
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.core.remote.RemoteConfigClient
import com.wenzhan.toolbox.core.remote.RemoteConfigRepository
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.CardBg2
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
fun HomeScreen(onOpenDetail: () -> Unit) {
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
    if (mode == "ble") {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            HomeTopBar(mode = "ble", onSwitchMode = { switchMode("smart") })
            BleBatteryContent()
        }
    } else {
    PullToRefreshBox(
        isRefreshing = state.loading,
        onRefresh = { BatteryRepository.refresh() },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                // 底部留白：让内容可完整滚出液态玻璃底栏（栏高64dp+边距16dp+呼吸）
                .padding(bottom = 96.dp)
        ) {
            HomeTopBar(mode = "smart", onSwitchMode = { switchMode("ble") })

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
                                "已绑定编号 ${AppStore.batterySn.take(3)}****${AppStore.batterySn.takeLast(3)}，重新登录无需再填",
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
                            label = { Text("电池编号（14 位字母数字，外壳可查）") },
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
            }

            Spacer(Modifier.height(14.dp))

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
private fun HomeTopBar(mode: String, onSwitchMode: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mode == "ble") {
                Text("蓝牙电显", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.width(8.dp))
                Text(
                    "内测",
                    fontSize = 11.5.sp,
                    color = Warn,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Warn.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                Text(
                    (BatteryRepository.state.value.snapshot?.typeName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "智霸$it" }) ?: "智霸锂电",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = Txt,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 编号未设置时不显示（新装 APP 不预置任何真实编号）
            if (mode == "smart" && AppStore.batterySn.isNotBlank()) {
                // 黑盒实测建议:顶栏改掩码显示,防旁观泄露完整编号
                Text(
                    AppStore.batterySn.take(3) + "****" + AppStore.batterySn.takeLast(3),
                    color = Mut,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(Txt.copy(alpha = 0.06f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            // v0.7.1 模式切换（替代原"↻ 刷新"按钮,下拉刷新已覆盖刷新语义）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Acc.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                    .clickable(onClick = onSwitchMode)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Icon(
                    // v0.7.1 二轮反馈:换双向箭头(⇄),明确表达"切换"语义
                    Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    tint = Acc,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (mode == "smart") "蓝牙" else "智霸",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Acc,
                )
            }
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

