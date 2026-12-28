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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ElectricBike
import androidx.compose.material.icons.outlined.Widgets
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzDialog
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzIconBtn
import com.wenzhan.toolbox.ui.components.WzLabel
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzRow
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.components.WzWarnBox
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.BadSoft
import com.wenzhan.toolbox.ui.theme.Line2
import com.wenzhan.toolbox.ui.theme.Num
import com.wenzhan.toolbox.ui.theme.Surface2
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

// 会话级更新弹窗「稍后」状态（按版本名记录；切 tab 重建 composition 不丢失，冷启动重置）
private var sessionUpdateDismissedVersion: String? = null
// 会话级强制更新标记（下载/安装期间 UpdateState 类型已不再是 Available，仍需保持强制）
private var sessionForcedUpdate = false

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenDetail: () -> Unit, onOpenAccount: () -> Unit = {}, onOpenNiu: () -> Unit = {}, onOpenWidget: () -> Unit = {}, onOpenControl: () -> Unit = onOpenDetail, onOpenLogin: (Boolean) -> Unit = {}) {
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
        WzSegs(
            items = listOf("智霸电池", "蓝牙电池"),
            selected = if (mode == "ble") 1 else 0,
            onSelect = { switchMode(if (it == 1) "ble" else "smart") },
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        )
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
                // 远程禁用：整页替换为禁用视图（原型 disabled 状态）
                WzCard(padding = 18.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(50.dp).background(BadSoft, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Block, null, tint = Bad, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("软件已被停用", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text(
                            cfg?.disabledMessage?.ifBlank { "该版本已停止服务" } ?: "该版本已停止服务",
                            color = Mut, fontSize = 11.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        WzBtn("重试", onClick = { RemoteConfigRepository.refreshAsync() }, block = true)
                        Text(
                            "蓝牙电池不受影响，可切到上方「蓝牙电池」继续使用",
                            fontSize = 11.5.sp, color = Dim, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 9.dp),
                        )
                    }
                }
            } else {
            // 未登录（首次打开/token 失效被清）：整块替换为登录引导，不露空数据（减法）
            val notLoggedIn = state.expired || state.error == "未登录"
            val noSn = !notLoggedIn && state.error == "未设置电池 SN"
            if (notLoggedIn || noSn) {
                if (notLoggedIn) {
                    // 未登录（原型 guest 状态）
                    WzCard(padding = 18.dp) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(50.dp).background(AccSoft, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                                Icon(com.wenzhan.toolbox.ui.icons.RoundedBattery, null, tint = Acc, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("登录电池账户", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Txt)
                            Spacer(Modifier.height(10.dp))
                            WzWarnBox("仅支持「智霸锂电」联网电池，其他品牌查询不到数据")
                            Spacer(Modifier.height(12.dp))
                            WzBtn("短信登录 / Token 登录", onClick = { onOpenLogin(false) }, block = true)
                            Spacer(Modifier.height(9.dp))
                            Text("不想登录？切到上方「蓝牙电池」，直接扫附近电池", fontSize = 11.5.sp, color = Dim, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                } else {
                    // 未设置电池编号（原型 nosn 状态）
                    WzCard(padding = 16.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WzPill("智霸电池")
                            Spacer(Modifier.width(8.dp))
                            WzPill("未设置电池编号", tone = WzTone.Warn)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("填写电池编号", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(10.dp))
                        WzWarnBox("仅支持「智霸锂电」联网电池，其他品牌查询不到数据")
                        Spacer(Modifier.height(12.dp))
                        var snInput by remember { mutableStateOf(if (AppStore.batterySn.length == SN_LENGTH) AppStore.batterySn else "") }
                        WzLabel("电池编号（14 位）")
                        WzField(
                            value = snInput,
                            onValueChange = { raw -> snInput = raw.uppercase().filter { it in 'A'..'Z' || it.isDigit() }.take(SN_LENGTH) },
                            placeholder = "输入 14 位电池编号", mono = true, unit = "${snInput.length} / $SN_LENGTH",
                        )
                        Spacer(Modifier.height(12.dp))
                        WzBtn("保存并刷新", onClick = { AppStore.batterySn = snInput; BatteryRepository.refresh() }, block = true, enabled = snInput.length == SN_LENGTH)
                        val m = AppStore.loginMobile
                        if (m.length == 11) {
                            Text("已登录 · ${m.take(3)}****${m.takeLast(4)}", fontSize = 11.5.sp, color = Dim, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                    }
                }
            } else {
                state.error?.let {
                    Text("刷新失败：$it", color = Warn, fontSize = 13.5.sp, modifier = Modifier.padding(vertical = 6.dp))
                }

            val snap = state.snapshot
            val pct = snap?.volume ?: 0

            WzCard(padding = 14.dp) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        FreshnessChip(snap)
                        Text("72V · 20 串", color = Mut, fontSize = 11.5.sp, fontFamily = Mono)
                    }
                    if (snap == null) {
                        // 首次无数据：骨架占位
                        Column(Modifier.padding(top = 14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                repeat(3) { Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Surface2)) }
                            }
                            Spacer(Modifier.height(10.dp))
                            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Surface2))
                            Spacer(Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Mut))
                                Text(
                                    "  ${if (state.loading) "正在获取电池数据…" else "尚未刷新，下拉可刷新"}",
                                    fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (state.loading) Txt else Mut,
                                )
                            }
                        }
                    } else {
                        // v0.8.x 充电模式：电流>0 时电池卡切换为十格电池 + 充电参数（F1 定稿），非充电态保持原圆环；Crossfade 过渡不硬跳
                        // 注意：Crossfade 内部是 Box（叠加淡入淡出），多行内容必须自己包 Column，否则会叠画
                        Crossfade(targetState = snap.isCharging(), label = "chargeMode") { isCharging ->
                        Column(Modifier.fillMaxWidth()) {
                        if (isCharging) {
                            ChargeFocusCard(snap)
                        } else {
                        IdleBatteryView(snap)
                        }
                        }
                        } // Column in Crossfade
                    }
                }
            }

            // 快捷入口：控制 / 详情 / 账户（原型三段按钮，仅在有数据时显示）
            if (snap != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WzBtn("控制", onClick = onOpenControl, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                    WzBtn("详情", onClick = onOpenDetail, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                    WzBtn("账户", onClick = onOpenAccount, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                }
            }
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
    var autoUpdateDismissedVersion by remember { mutableStateOf(sessionUpdateDismissedVersion) }
    LaunchedEffect(Unit) {
        // 仅进程内首次（Idle）自动检查；切 tab 回来不再重复检查/重弹已稍后的更新
        if (com.wenzhan.toolbox.core.update.UpdateManager.state.value is com.wenzhan.toolbox.core.update.UpdateManager.State.Idle) {
            com.wenzhan.toolbox.core.update.UpdateManager.check()
        }
    }
    val ctxForUpdate = androidx.compose.ui.platform.LocalContext.current

    // v0.8.x 强制更新规则:第二位数更大(minor)必须更新——不可关闭,直至完成安装;patch 更新可稍后
    val activeUpdate = updateState.let { it as? com.wenzhan.toolbox.core.update.UpdateManager.State.Available }
    val updateInFlight = updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.Downloading ||
        updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.DownloadFailed ||
        updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.InstallReady
    LaunchedEffect(activeUpdate) {
        if (activeUpdate?.forceUpdate == true) sessionForcedUpdate = true
    }
    LaunchedEffect(updateState) {
        if (updateState is com.wenzhan.toolbox.core.update.UpdateManager.State.UpToDate) sessionForcedUpdate = false
    }
    val updateForced = activeUpdate?.forceUpdate == true || (sessionForcedUpdate && updateInFlight)
    val showUpdateDialog = when {
        updateForced -> activeUpdate != null || updateInFlight
        activeUpdate != null -> autoUpdateDismissedVersion != activeUpdate.versionName
        updateInFlight -> autoUpdateDismissedVersion == null
        else -> false
    }
    fun dismissUpdateDialog() {
        if (!updateForced) {
            val v = activeUpdate?.versionName ?: ""
            autoUpdateDismissedVersion = v
            sessionUpdateDismissedVersion = v
        }
    }
    if (showUpdateDialog) {
        val av = activeUpdate
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { dismissUpdateDialog() },
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = !updateForced,
                dismissOnClickOutside = !updateForced,
            ),
        ) {
            WzCard(padding = 16.dp) {
                Text(
                    when {
                        updateForced -> if (av != null) "必须更新 v${av.versionName}" else "必须更新 · 更新进行中"
                        av != null -> "发现新版本 v${av.versionName}"
                        else -> "更新进行中"
                    },
                    fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = Txt,
                )
                Spacer(Modifier.height(10.dp))
                UpdateStateContent(
                    state = updateState,
                    onCheck = { com.wenzhan.toolbox.core.update.UpdateManager.check() },
                    onDownload = { com.wenzhan.toolbox.core.update.UpdateManager.download(ctxForUpdate) },
                    onRetryDownload = { com.wenzhan.toolbox.core.update.UpdateManager.retryDownload(ctxForUpdate) },
                    onInstall = { com.wenzhan.toolbox.core.update.UpdateManager.install(ctxForUpdate) },
                    onDismiss = { dismissUpdateDialog() },
                )
            }
        }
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
        WzDialog(
            title = p.title.ifEmpty { "公告" },
            body = p.content,
            confirmText = p.buttonText.ifBlank { "知道了" },
            onConfirm = { ack() },
            dismissText = null,
            onDismiss = { ack() },
        )
    }
}

@Composable
private fun HomeTopBar(mode: String, onOpenAccount: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 2.dp, top = 8.dp, bottom = 6.dp).heightIn(min = 46.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("电池", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Txt, letterSpacing = 0.2.sp)
                // 编号未设置时不显示（新装 APP 不预置任何真实编号）；掩码显示防旁观泄露
                if (mode == "smart" && AppStore.batterySn.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(5.dp)).border(1.dp, Line2, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            AppStore.batterySn.take(3) + " **** " + AppStore.batterySn.takeLast(3),
                            color = Mut, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = Mono,
                        )
                    }
                }
            }
            Text(
                if (mode == "ble") "蓝牙电池 · 本地扫描" else "智霸锂电 · 云端查询",
                fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Mut,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            WzIconBtn(Icons.Filled.Refresh, onClick = {
                if (mode == "ble") BleBatteryRefresh.trigger() else BatteryRepository.refresh()
            }, contentDescription = "刷新")
            WzIconBtn(Icons.Filled.Person, onClick = onOpenAccount, contentDescription = "智霸账户")
        }
    }
}

/** 固定在底栏上方的两个入口：小牛车机 / 桌面小组件（原型 .home-foot）。 */
@Composable
private fun HomeFooter(onOpenNiu: () -> Unit, onOpenWidget: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WzRow(
            title = "小牛车机", sub = "蓝牙连接 · 48 / 60 / 72V 调压",
            icon = Icons.Outlined.ElectricBike, iconTint = Txt,
            onClick = onOpenNiu, end = { WzPill("调压") },
        )
        WzRow(
            title = "桌面小组件", sub = "4×2 · 充电时显示 功率 / 电流 / 电压",
            icon = Icons.Outlined.Widgets, iconTint = Txt,
            onClick = onOpenWidget, end = { WzPill("预览", tone = WzTone.Mute) },
        )
    }
}

/** 新鲜度：圆点 + 文案（原型 .fresh，无底色药丸）。 */
@Composable
private fun FreshnessChip(snap: BatteryRepository.Snapshot?) {
    val (text, color) = if (snap == null) {
        "未刷新" to Mut
    } else if (snap.reportTime == 0L) {
        "上报时间未知" to Warn
    } else {
        val ageMin = TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - snap.reportTime)
        when {
            ageMin <= 5 -> "在线 · $ageMin 分钟前上报" to Acc
            ageMin <= 30 -> "$ageMin 分钟前上报" to Warn
            else -> "⚠ $ageMin 分钟未上报 · 可能过期" to Bad
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

/** 静置 / 低电量视图（原型 idle / low 卡）：196dp 圆环 + 状态行 + 温度/压差/电压一行。 */
@Composable
private fun IdleBatteryView(snap: BatteryRepository.Snapshot) {
    val pct = snap.volume
    val fc = when {
        pct < 20 -> Bad
        pct <= 30 -> Warn
        else -> Acc
    }
    val trackColor = Surface2
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(196.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val stroke = 8.dp.toPx()
                val inset = stroke / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
                drawArc(
                    color = fc.copy(alpha = 0.5f), startAngle = -90f, sweepAngle = 360f * pct.coerceIn(0, 100) / 100f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$pct", fontSize = 64.sp, lineHeight = 64.sp, fontWeight = FontWeight.Bold, color = Num, fontFamily = Mono)
                Text("%", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Num.copy(alpha = 0.75f), modifier = Modifier.padding(start = 3.dp, bottom = 14.dp))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        if (pct < 20) WzPill("低电量 · 建议先充电", tone = WzTone.Warn) else WzPill("静置中")
        val cur = BatteryFormat.currentANum(snap.current)
        val curStr = if (cur.isNaN()) "0" else if (cur == Math.floor(cur)) cur.toInt().toString() else "%.1f".format(cur)
        Text("电流 ${curStr}A · 预计可骑 ${(pct * 71) / 100} km", fontSize = 11.5.sp, color = Mut)
    }
    Spacer(Modifier.height(8.dp))
    val temp = BatteryFormat.tempC(snap.temp).toDoubleOrNull()
    val tempColor = when {
        temp == null -> Txt
        temp >= 60 -> Bad
        temp >= 45 -> Warn
        else -> Txt
    }
    val diff = snap.diffMv
    val diffColor = when {
        diff >= 100 -> Bad
        diff >= 20 -> Warn
        else -> Txt
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text("温度 ", fontSize = 11.5.sp, color = Mut)
        Text("${BatteryFormat.tempC(snap.temp)}°C", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tempColor, fontFamily = Mono)
        Text(" · 压差 ", fontSize = 11.5.sp, color = Mut)
        Text("${diff}mV", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = diffColor, fontFamily = Mono)
        Text(" · 电压 ", fontSize = 11.5.sp, color = Mut)
        Text("${BatteryFormat.voltageV(snap.voltage)}V", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono)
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

