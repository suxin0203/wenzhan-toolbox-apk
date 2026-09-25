package com.wenzhan.toolbox.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.core.remote.RemoteConfigClient
import com.wenzhan.toolbox.core.remote.RemoteConfigRepository
import com.wenzhan.toolbox.core.battery.MemberClient
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.service.BatteryMonitorService
import com.wenzhan.toolbox.service.CapsuleOverlayService
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(activity: ComponentActivity, onOpenLogs: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var tokenSet by remember { mutableStateOf(AppStore.token.isNotEmpty()) }
    var sn by remember { mutableStateOf(AppStore.batterySn) }
    var intervalText by remember { mutableStateOf(AppStore.intervalSec.toString()) }
    // SN / 间隔均为自动保存（间隔即时保存，SN 防抖 500ms），无需手动保存按钮
    var savedHint by remember { mutableStateOf("") }
    LaunchedEffect(sn) {
        kotlinx.coroutines.delay(500)
        if (sn.isNotBlank() && sn != AppStore.batterySn) {
            AppStore.batterySn = sn
            savedHint = "电池编号已自动保存"
        }
    }
    LaunchedEffect(savedHint) {
        if (savedHint.isNotEmpty()) {
            kotlinx.coroutines.delay(2000)
            savedHint = ""
        }
    }
    val monitorOn by BatteryMonitorService.running.collectAsStateWithLifecycle()
    val overlayOn by CapsuleOverlayService.running.collectAsStateWithLifecycle()
    var capsuleSize by remember { mutableStateOf(AppStore.capsuleSize) }
    var overlayPermissionHint by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showTokenDialog by remember { mutableStateOf(false) }
    var showSmsDialog by remember { mutableStateOf(false) }
    var configUrlText by remember { mutableStateOf(AppStore.configUrl) }
    val remoteState by RemoteConfigRepository.state.collectAsStateWithLifecycle()
    val remoteVersionText = remoteState.config?.update?.versionName
        ?.takeIf { it.isNotEmpty() } ?: "--"
    // 远程配置地址即时保存（写入后下次启动生效）
    LaunchedEffect(configUrlText) {
        kotlinx.coroutines.delay(400)
        if (configUrlText != AppStore.configUrl) AppStore.configUrl = configUrlText
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("设置", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Spacer(Modifier.height(12.dp))

        // 登录（二选一）
        Text("登录", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("登录状态", color = Mut, fontSize = 12.sp)
                    Text(
                        if (tokenSet) "已登录 · ${AppStore.token.take(8)}…" else "未登录",
                        color = if (tokenSet) Acc else Warn, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showTokenDialog = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("token 登录") }
                    OutlinedButton(
                        onClick = { showSmsDialog = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("短信登录") }
                }
                Text("失效自动判定：任何接口返回 code 4001 / 3", color = Mut, fontSize = 10.5.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        // 电池
        Text("电池", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = sn,
                    onValueChange = { sn = it.trim() },
                    label = { Text("电池编号 batterySn") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("自动刷新间隔（秒）", color = Mut, fontSize = 12.sp)
                OutlinedTextField(
                    value = intervalText,
                    onValueChange = { raw ->
                        intervalText = raw.filter(Char::isDigit).take(4)
                        intervalText.toIntOrNull()?.let { AppStore.intervalSec = it.coerceIn(15, 3600) }
                        savedHint = "刷新间隔已自动保存（${AppStore.intervalSec} 秒）"
                    },
                        modifier = Modifier.width(110.dp),
                        singleLine = true,
                        trailingIcon = { Text("秒", fontSize = 11.sp, color = Mut) }
                    )
                }
                Text("修改后自动保存；默认 60 秒（与小程序一致）；息屏后自动降为 5 分钟", color = Mut, fontSize = 10.5.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { BatteryRepository.refresh() }, modifier = Modifier.fillMaxWidth()) { Text("立即刷新") }
                if (savedHint.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("✓ " + savedHint, color = Acc, fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // 后台监控
        Text("后台监控", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("常驻通知监控", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
        }

        Spacer(Modifier.height(12.dp))
        // 悬浮胶囊
        Text("悬浮胶囊", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("悬浮窗显示", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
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

        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(12.dp))
        // 排查工具
        Text("排查工具", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Card(Modifier.fillMaxWidth().clickable { onOpenLogs() }, colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("请求日志", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("本地 500 条 · 报错时查看 · 可导出", color = Mut, fontSize = 11.sp)
                }
                Text("›", color = Mut, fontSize = 16.sp)
            }
        }

        if (message.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(message, color = Acc, fontSize = 11.5.sp)
        }

        Spacer(Modifier.height(12.dp))
        // 关于
        Text("关于", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("当前版本", color = Mut, fontSize = 12.sp)
                    Text(com.wenzhan.toolbox.BuildConfig.VERSION_NAME, color = Color.White, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("接口最新版本", color = Mut, fontSize = 12.sp)
                    Text(remoteVersionText, color = Color.White, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("数据来源", color = Mut, fontSize = 12.sp)
                    Text("智霸锂电官方接口（只读）", color = Color.White, fontSize = 12.sp)
                }
                Text(
                    "个人自用工具。门锁密码离线生成；请勿泄露 token 与管理员密码。",
                    color = Color(0xFF5C6575), fontSize = 10.5.sp, lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showTokenDialog) {
        TokenLoginDialog(onDismiss = { showTokenDialog = false; message = "" })
    }
    if (showSmsDialog) {
        SmsLoginDialog(
            onDismiss = { showSmsDialog = false; message = "" },
            onLoginSuccess = {
                showSmsDialog = false
                tokenSet = true
                message = "短信登录成功，已刷新数据"
                BatteryRepository.refresh()
            }
        )
    }
}
