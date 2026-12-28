package com.wenzhan.toolbox.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.BuildConfig
import com.wenzhan.toolbox.core.update.UpdateManager
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.service.BatteryMonitorService
import com.wenzhan.toolbox.service.CapsuleOverlayService
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzChevron
import com.wenzhan.toolbox.ui.components.WzDivider
import com.wenzhan.toolbox.ui.components.WzLink
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzRow
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.components.WzSheet
import com.wenzhan.toolbox.ui.components.WzSwitch
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.AppTheme
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn

/**
 * 「我的」（原型 scr-mine）：只放显示与系统 —— 主题、常驻通知、悬浮胶囊、桌面小组件、日志、检查更新、关于。
 * 没有账户（账户跟着电池走）；日志沉在底部；检查更新走底部抽屉。
 */
@Composable
fun SettingsScreen(
    activity: ComponentActivity,
    onOpenLogs: () -> Unit,
    onOpenWidget: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    val context = LocalContext.current
    val monitorOn by BatteryMonitorService.running.collectAsStateWithLifecycle()
    val overlayOn by CapsuleOverlayService.running.collectAsStateWithLifecycle()
    val updateState by UpdateManager.state.collectAsStateWithLifecycle()
    var capsuleSize by remember { mutableStateOf(AppStore.capsuleSize) }
    var overlayPermissionHint by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }

    val themeKeys = listOf("system", "light", "dark")
    val themeLabels = listOf("系统", "浅色", "深色")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "我的")
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 96.dp).animateContentSize(tween(200))) {
            // ===== 显示与开关（一张卡内多行）=====
            WzCard(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("主题", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        WzSegs(
                            items = themeLabels,
                            selected = themeKeys.indexOf(AppTheme.mode).coerceAtLeast(0),
                            onSelect = { i -> AppTheme.mode = themeKeys[i]; AppStore.themeMode = themeKeys[i] },
                            modifier = Modifier.width(172.dp),
                            small = true,
                        )
                    }
                    WzDivider()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("常驻通知监控", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                            Text("按间隔轮询，显示电量 / 温度 / 压差", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 2.dp))
                        }
                        WzSwitch(checked = monitorOn, onChange = { on ->
                            if (on) BatteryMonitorService.start(context) else BatteryMonitorService.stop(context)
                        })
                    }
                    WzDivider()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("悬浮胶囊", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
                        WzSwitch(checked = overlayOn, onChange = { on ->
                            if (on && !CapsuleOverlayService.canDraw(context)) {
                                overlayPermissionHint = true
                            } else {
                                overlayPermissionHint = false
                                if (on) CapsuleOverlayService.start(context) else CapsuleOverlayService.stop(context)
                            }
                        })
                    }
                    if (overlayPermissionHint) {
                        WzLink(
                            "需要「显示悬浮窗」权限，点此去授权 →",
                            onClick = {
                                try {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                    )
                                } catch (t: Throwable) {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                                }
                            },
                            color = Warn,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    if (overlayOn) {
                        WzDivider()
                        val sizeKeys = listOf("s", "m", "l")
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("胶囊大小", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                            WzSegs(
                                items = listOf("小", "标准", "大"),
                                selected = sizeKeys.indexOf(capsuleSize).coerceAtLeast(1),
                                onSelect = { i ->
                                    capsuleSize = sizeKeys[i]
                                    AppStore.capsuleSize = sizeKeys[i]
                                    if (CapsuleOverlayService.running.value) CapsuleOverlayService.start(context)
                                },
                                modifier = Modifier.width(140.dp),
                                small = true,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            WzSecTitle("桌面与排查")
            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "桌面小组件", sub = "4×2 · 充电时显示功率 / 电流 / 电压",
                icon = Icons.Outlined.Widgets, iconTint = Txt,
                onClick = onOpenWidget,
                end = { WzPill("预览", tone = WzTone.Mute) },
            )
            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "日志", sub = "请求 / 蓝牙 / 小牛 · 低频，排查时才用",
                icon = Icons.Outlined.Article, iconTint = Txt,
                onClick = onOpenLogs, end = { WzChevron() },
            )

            Spacer(Modifier.height(14.dp))
            WzSecTitle("系统")
            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "检查更新", sub = "当前 v${BuildConfig.VERSION_NAME} · GitHub Releases",
                icon = Icons.Outlined.Download, iconTint = Txt,
                onClick = { showUpdateSheet = true; if (updateState is UpdateManager.State.Idle) UpdateManager.check() },
                end = { WzBtn("检查", onClick = { showUpdateSheet = true; UpdateManager.check() }, small = true, kind = WzBtnKind.Line) },
            )
            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "关于", sub = "版本、作者、GitHub、公众号",
                icon = Icons.Outlined.Info, iconTint = Txt,
                onClick = onOpenAbout, end = { WzChevron() },
            )
        }
    }

    if (showUpdateSheet) {
        WzSheet(onDismiss = { showUpdateSheet = false }, title = "检查更新") {
            Column(Modifier.fillMaxWidth()) {
                WzCard(flat = true, tight = true) {
                    Text("当前 v${BuildConfig.VERSION_NAME} · GitHub Releases", fontSize = 11.5.sp, color = Mut)
                    if (updateState is UpdateManager.State.Idle || updateState is UpdateManager.State.UpToDate) {
                        Text(
                            if (updateState is UpdateManager.State.UpToDate) "✓ 已是最新版本" else "点下方按钮检查更新",
                            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Acc, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (updateState !is UpdateManager.State.Idle) {
                    UpdateStateContent(
                        state = updateState,
                        onCheck = { UpdateManager.check() },
                        onDownload = { UpdateManager.download(context) },
                        onRetryDownload = { UpdateManager.retryDownload(context) },
                        onInstall = { UpdateManager.install(context) },
                        onDismiss = { showUpdateSheet = false },
                    )
                } else {
                    WzBtn("检查更新", onClick = { UpdateManager.check() }, block = true)
                }
            }
        }
    }
}
