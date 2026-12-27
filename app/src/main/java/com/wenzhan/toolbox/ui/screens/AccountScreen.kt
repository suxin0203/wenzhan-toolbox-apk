package com.wenzhan.toolbox.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.components.InfoDot
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn

/**
 * v0.8.2 智霸账户（跟着电池走）：从首页右上角人像进入。
 * 登录态 / 复制 Token / 切换账号 / 退出登录 / 电池编号 / 自动刷新间隔 / 保存（二次确认）。
 */
@Composable
fun AccountScreen(onBack: () -> Unit) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    var sn by remember { mutableStateOf(AppStore.batterySn) }
    var intervalText by remember { mutableStateOf(AppStore.intervalSec.toString()) }
    var savedHint by remember { mutableStateOf("") }
    var tokenSet by remember { mutableStateOf(AppStore.token.isNotEmpty()) }
    var showSmsLogin by remember { mutableStateOf(false) }
    var showTokenLogin by remember { mutableStateOf(false) }
    var showSaveConfirm by remember { mutableStateOf(false) }
    var copiedToken by remember { mutableStateOf(false) }
    val tokenValid = tokenSet && !state.expired && AppStore.token.isNotEmpty()
    val ctx = LocalContext.current

    LaunchedEffect(savedHint) {
        if (savedHint.isNotEmpty()) { kotlinx.coroutines.delay(2000); savedHint = "" }
    }
    LaunchedEffect(copiedToken) {
        if (copiedToken) { kotlinx.coroutines.delay(2000); copiedToken = false }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("智霸账户", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(6.dp))

        OutlinedCard(
            colors = CardDefaults.outlinedCardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("登录账户", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (tokenValid) {
                                val m = AppStore.loginMobile
                                if (m.length == 11) "已登录 · " + m.take(3) + "****" + m.takeLast(4)
                                else "已登录 · " + AppStore.token.take(8) + "…"
                            } else "未登录 · 点击登录",
                            color = if (tokenValid) Acc else Warn,
                            fontSize = 12.5.sp,
                            modifier = Modifier.clickable(enabled = !tokenValid) { showSmsLogin = true },
                        )
                    }
                    if (tokenValid) {
                        Text(
                            if (copiedToken) "✓ 已复制" else "复制 Token",
                            color = Acc, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("token", AppStore.token))
                                copiedToken = true
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (tokenValid) "切换账号" else "短信登录",
                        color = Acc, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showSmsLogin = true },
                    )
                    Text(
                        "Token 登录",
                        color = Acc, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showTokenLogin = true },
                    )
                    if (tokenValid) {
                        Text(
                            "退出登录",
                            color = Mut, fontSize = 12.5.sp,
                            modifier = Modifier.clickable {
                                AppStore.token = ""
                                tokenSet = false
                                BatteryRepository.refresh()
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedCard(
            colors = CardDefaults.outlinedCardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = sn,
                    onValueChange = { sn = it.uppercase().filter { ch -> ch in 'A'..'Z' || ch.isDigit() }.take(14) },
                    label = { Text("电池编号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("自动刷新间隔", color = Mut, fontSize = 13.5.sp)
                        Spacer(Modifier.width(6.dp))
                        InfoDot("默认 60 秒，可填 15 ~ 3600 秒。页面、常驻通知监控与悬浮胶囊共用这一间隔。")
                    }
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { raw -> intervalText = raw.filter(Char::isDigit).take(4) },
                        modifier = Modifier.width(110.dp),
                        singleLine = true,
                        trailingIcon = { Text("秒", fontSize = 12.5.sp, color = Mut) },
                    )
                }
                if (savedHint.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("✓ " + savedHint, color = Acc, fontSize = 12.5.sp)
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { showSaveConfirm = true }, modifier = Modifier.fillMaxWidth()) { Text("保存") }
            }
        }
    }

    if (showSaveConfirm) {
        AlertDialog(
            onDismissRequest = { showSaveConfirm = false },
            title = { Text("确认保存电池设置") },
            text = { Text("编号：${sn.ifBlank { "（空）" }}\n刷新间隔：${intervalText.ifBlank { "60" }} 秒") },
            confirmButton = {
                TextButton(onClick = {
                    if (sn.isBlank()) {
                        savedHint = "编号不能为空"
                    } else {
                        AppStore.batterySn = sn.trim()
                        intervalText.toIntOrNull()?.let { AppStore.intervalSec = it.coerceIn(15, 3600) }
                        savedHint = "已保存"
                        BatteryRepository.refresh()
                    }
                    showSaveConfirm = false
                }) { Text("确认保存") }
            },
            dismissButton = { TextButton(onClick = { showSaveConfirm = false }) { Text("取消") } },
        )
    }
    if (showSmsLogin) {
        SmsLoginDialog(
            onDismiss = { showSmsLogin = false },
            onLoginSuccess = { showSmsLogin = false; tokenSet = AppStore.token.isNotEmpty() },
            onSwitchToToken = { showSmsLogin = false; showTokenLogin = true },
        )
    }
    if (showTokenLogin) {
        TokenLoginDialog(
            onDismiss = { showTokenLogin = false; tokenSet = AppStore.token.isNotEmpty() },
            onSwitchToSms = { showTokenLogin = false; showSmsLogin = true },
        )
    }
}
