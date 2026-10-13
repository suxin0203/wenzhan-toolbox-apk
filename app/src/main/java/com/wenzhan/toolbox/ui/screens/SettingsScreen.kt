package com.wenzhan.toolbox.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.activity.ComponentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.service.BatteryMonitorService
import com.wenzhan.toolbox.service.CapsuleOverlayService
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AppTheme
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Warn

@Composable
fun SettingsScreen(activity: ComponentActivity, onOpenLogs: () -> Unit) {
    val context = LocalContext.current
    var tokenSet by remember { mutableStateOf(AppStore.token.isNotEmpty()) }
    var message by remember { mutableStateOf("") }

    val monitorOn by BatteryMonitorService.running.collectAsStateWithLifecycle()
    val overlayOn by CapsuleOverlayService.running.collectAsStateWithLifecycle()
    var capsuleSize by remember { mutableStateOf(AppStore.capsuleSize) }
    var overlayPermissionHint by remember { mutableStateOf(false) }
    var debugOpen by remember { mutableStateOf(false) }
    var configUrlText by remember { mutableStateOf(AppStore.configUrl) }
    LaunchedEffect(configUrlText) {
        kotlinx.coroutines.delay(400)
        if (configUrlText != AppStore.configUrl) AppStore.configUrl = configUrlText
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("设置", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
        Spacer(Modifier.height(16.dp))

        // ===== 外观 =====
        SectionLabel("外观")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("主题", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (key, label) ->
                        SegmentedButton(
                            selected = AppTheme.mode == key,
                            onClick = {
                                AppTheme.mode = key
                                AppStore.themeMode = key
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = listOf("system","light","dark").indexOf(key), count = 3),
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // ===== 账户 =====
        SectionLabel("账户")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("登录状态", color = Mut, fontSize = 12.sp)
                    Text(
                        if (tokenSet) {
                            val m = AppStore.loginMobile
                            // 与小程序同款脱敏：前3 + **** + 后4
                            if (m.length == 11) "已登录 · ${m.take(3)}****${m.takeLast(4)}"
                            else "已登录 · ${AppStore.token.take(8)}…"
                        } else "未登录",
                        color = if (tokenSet) Acc else Warn, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("登录/掉线重登在首页操作；仅支持智霸锂电，失效自动判定 code 4001 / 3", color = Mut, fontSize = 10.5.sp)
            }
        }

        Spacer(Modifier.height(16.dp))
        // ===== 电池显示（通知 + 悬浮窗合并为一卡）=====
        SectionLabel("电池显示")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp).animateContentSize(tween(220))) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("常驻通知监控", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text("通知栏常驻显示电量 / 温度 / 压差", color = Mut, fontSize = 11.sp)
                    }
                    Switch(checked = monitorOn, onCheckedChange = { on ->
                        if (on) {
                            BatteryMonitorService.start(context)
                            message = "监控已开启"
                        } else {
                            BatteryMonitorService.stop(context)
                            message = "监控已关闭"
                        }
                    })
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Line)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("悬浮胶囊", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text("悬浮在所有界面上，可拖动", color = Mut, fontSize = 11.sp)
                    }
                    Switch(checked = overlayOn, onCheckedChange = { on ->
                        if (on && !CapsuleOverlayService.canDraw(context)) {
                            overlayPermissionHint = true
                        } else {
                            overlayPermissionHint = false
                            if (on) CapsuleOverlayService.start(context) else CapsuleOverlayService.stop(context)
                        }
                    })
                }
                if (overlayOn) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("胶囊大小", color = Mut, fontSize = 12.sp)
                        Row {
                            listOf("s" to "小", "m" to "标准", "l" to "大").forEach { (key, label) ->
                                FilterChip(
                                    selected = capsuleSize == key,
                                    onClick = {
                                        capsuleSize = key
                                        AppStore.capsuleSize = key
                                        if (CapsuleOverlayService.running.value) CapsuleOverlayService.start(context) // 重启应用档位
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (overlayPermissionHint) {
                    Spacer(Modifier.height(8.dp))
                    Text("需要「显示悬浮窗」权限，点此去授权 →", color = Warn, fontSize = 11.5.sp, modifier = Modifier.clickable {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            )
                        } catch (t: Throwable) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                        }
                    })
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // ===== 排查工具 =====
        SectionLabel("排查工具")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(4.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenLogs() }.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("请求日志", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text("本地 500 条 · 报错时查看 · 可导出", color = Mut, fontSize = 11.sp)
                    }
                    Text("›", color = Mut, fontSize = 16.sp)
                }
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = Line)
                Row(
                    Modifier.fillMaxWidth().clickable { debugOpen = !debugOpen }.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("开发者选项", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text("远程配置地址覆盖（仅排查用）", color = Mut, fontSize = 11.sp)
                    }
                    Text(if (debugOpen) "▴" else "▾", color = Mut, fontSize = 12.sp)
                }
                if (debugOpen) {
                    androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                        androidx.compose.material3.OutlinedTextField(
                            value = configUrlText,
                            onValueChange = { configUrlText = it.trim() },
                            label = { Text("配置地址，留空用默认") },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Txt),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (message.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(message, color = Acc, fontSize = 11.5.sp)
        }

        Spacer(Modifier.height(16.dp))
        // ===== 关于 =====
        SectionLabel("关于")
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("当前版本", color = Mut, fontSize = 12.sp)
                    Text(com.wenzhan.toolbox.BuildConfig.VERSION_NAME, color = Txt, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("数据来源", color = Mut, fontSize = 12.sp)
                    Text("智霸锂电官方接口（只读）", color = Txt, fontSize = 12.sp)
                }
                Spacer(Modifier.height(14.dp))
                // 作者信息
                Text("作者 suxin0203", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.height(4.dp))
                Text(
                    "GitHub",
                    fontSize = 11.5.sp,
                    color = Acc,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/suxin0203"))
                            )
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                // 公众号二维码
                Text("扫码关注公众号", color = Mut, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.wenzhan.toolbox.R.drawable.about_wechat_qr),
                    contentDescription = "公众号二维码",
                    modifier = Modifier
                        .size(168.dp)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(6.dp),
                )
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
