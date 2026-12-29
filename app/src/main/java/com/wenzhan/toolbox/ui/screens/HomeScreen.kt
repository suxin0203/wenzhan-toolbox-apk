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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalConfiguration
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
import com.wenzhan.toolbox.ui.theme.tempColorFor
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
fun HomeScreen(onOpenDetail: () -> Unit, onOpenAccount: () -> Unit = {}, onOpenControl: () -> Unit = onOpenDetail, onOpenLogin: (Boolean) -> Unit = {}) {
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
                            .padding(top = 8.dp, bottom = 104.dp)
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
                            "蓝牙电池仍可用",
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
                            WzWarnBox("仅支持智霸锂电联网电池")
                            Spacer(Modifier.height(12.dp))
                            WzBtn("短信登录 / Token 登录", onClick = { onOpenLogin(false) }, block = true)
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
                        WzWarnBox("仅支持智霸锂电联网电池")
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
                    FreshnessChip(snap)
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
                                    "  ${if (state.loading) "正在获取电池数据…" else "请求超时，下拉重试"}",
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

            // 快捷入口：控制 / 详情（各自独立一页；账户只走右上角人像）
            if (snap != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WzBtn("控制", onClick = onOpenControl, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                    WzBtn("详情", onClick = onOpenDetail, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                }
                Spacer(Modifier.height(12.dp))
                // 电量记录：标题 + 24 小时曲线（详情抽屉里可看 7 天 / 清除）
                BatteryRecordCard(sn = AppStore.batterySn)
            }
            }
            }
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
                usePlatformDefaultWidth = false,
            ),
        ) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                WzCard(modifier = Modifier.widthIn(max = 420.dp), padding = 16.dp) {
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
                        showTitle = av == null,
                    )
                }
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

/**
 * 静置 / 低电量视图：大圆环 + 大百分比为主体（直径按屏宽自适应放大，仍保证一屏不滚动），
 * 下方三格 电芯温度 / 单体压差 / 总电压 居中，数值与单位按基线对齐。
 */
@Composable
private fun IdleBatteryView(snap: BatteryRepository.Snapshot) {
    val pct = snap.volume
    val fc = when {
        pct < 20 -> Bad
        pct <= 30 -> Warn
        else -> Acc
    }
    val temp = BatteryFormat.tempC(snap.temp).toDoubleOrNull()
    val tempColor = tempColorFor(temp)
    val diff = snap.diffMv
    val diffColor = when {
        diff >= 100 -> Bad
        diff >= 20 -> Warn
        else -> Acc
    }
    val cfg = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    // 预留高度：顶栏 + 来源分段 + 卡片（新鲜度行 / 三格 / 内边距）+ 底栏留白；低电量多一行药丸
    val reserveDp = (if (pct < 20) 422f else 396f) + (fontScale - 1f).coerceAtLeast(0f) * 120f
    val trackColor = Surface2
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
        // 宽度占卡片内宽 90%（左右留一点）；高度保证控制/详情按钮在首屏（电量记录卡在下方随页面滚动）
        val byWidth = maxWidth.value * 0.90f
        val heightLimit = cfg.screenHeightDp - reserveDp
        val ring = minOf(byWidth, heightLimit.coerceAtLeast(180f), 380f).dp
        val stroke = (ring.value * 0.042f).dp
        // 百分比在圆环内尽量大（0.40 比例），并抵消系统字体缩放，避免 1.3× 字体时数字撑出圆环
        val numSp = ring.value * 0.40f / fontScale
        val unitSp = numSp * 0.30f
        Box(Modifier.size(ring), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val sw = stroke.toPx()
                val inset = sw / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
                drawArc(
                    color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arcSize,
                    style = Stroke(sw),
                )
                drawArc(
                    color = fc.copy(alpha = 0.5f), startAngle = -90f, sweepAngle = 360f * pct.coerceIn(0, 100) / 100f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arcSize,
                    style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
            Row {
                Text(
                    "$pct", fontSize = numSp.sp, lineHeight = numSp.sp, fontWeight = FontWeight.Bold, color = Num,
                    fontFamily = Mono, modifier = Modifier.alignByBaseline(),
                )
                Text(
                    "%", fontSize = unitSp.sp, fontWeight = FontWeight.Bold, color = Num.copy(alpha = 0.75f),
                    modifier = Modifier.padding(start = 4.dp).alignByBaseline(),
                )
            }
        }
    }
    if (pct < 20) {
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            WzPill("低电量 · 建议先充电", tone = WzTone.Warn)
        }
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth()) {
        IdleStat("电芯温度", BatteryFormat.tempC(snap.temp), "°C", tempColor, Modifier.weight(1f))
        IdleStat("单体压差", "$diff", "mV", diffColor, Modifier.weight(1f))
        IdleStat("总电压", BatteryFormat.voltageV(snap.voltage), "V", Txt, Modifier.weight(1f))
    }
}

/** 静置卡三格之一：标签与数值居中，数值与单位按基线对齐（三格单位同一水平线） */
@Composable
private fun IdleStat(label: String, value: String, unit: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, color = Mut, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Row {
            Text(
                value, fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = color,
                fontFamily = Mono, modifier = Modifier.alignByBaseline(),
            )
            Text(
                unit, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 2.dp).alignByBaseline(),
            )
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

    // 状态行：左药丸是唯一状态文案；右预计充满时间（已充满时只留药丸 + 一句提示，不重复「已充满」）
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChargePhasePill(phase)
        if (phase == 2) {
            Text("拔掉充电器", fontSize = 13.sp, color = Mut, maxLines = 1)
        } else {
            Column(horizontalAlignment = Alignment.End) {
                Row {
                    Text("预计 ", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                    Text(
                        clock ?: "--:--",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (clock != null) Txt else Dim,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(" 充满", fontSize = 13.sp, color = Mut, modifier = Modifier.alignByBaseline())
                }
                val sub = when {
                    phase == 1 -> if (remain != null) "涓流充电 · 还需 $remain" else "涓流充电"
                    else -> if (remain != null && clock != null) "还需 $remain" else ""
                }
                if (sub.isNotEmpty()) Text(sub, fontSize = 13.sp, color = Mut, maxLines = 1)
            }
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
                .border(3.dp, Txt.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                .background(Txt.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
                // 左右多留一点内边距 + 两端电芯略窄，避免贴着圆角边框被“挡住”
                .padding(start = 11.dp, end = 11.dp, top = 7.dp, bottom = 7.dp)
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
                    val cellWeight = if (i == 0 || i == CHARGE_SEGMENTS - 1) 0.78f else 1f
                    Segment(
                        st, fc,
                        ripple = if (motion) ripples[i].value else 1f,
                        breath = if (motion) breath.value else 1f,
                        modifier = Modifier.weight(cellWeight).fillMaxHeight(),
                    )
                }
            }
            // 百分比居中嵌在电池里，纯描边字（无底色块）
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PctLabel(pct, outlined = true)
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
        base.copy(drawStyle = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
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
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (outline) outlineColor else Txt,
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
    val tempColor = tempColorFor(temp)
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

