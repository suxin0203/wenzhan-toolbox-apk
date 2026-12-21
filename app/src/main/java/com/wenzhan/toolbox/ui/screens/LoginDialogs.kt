package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.core.battery.MemberClient
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 登录框顶部醒目提示：只支持智霸锂电，避免其他品牌用户白注册白登录。 */
@Composable
private fun ZhibaOnlyNotice() {
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth()
            .background(Color(0x1AF23645), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            "⚠ 仅支持「智霸锂电」电池\n其他品牌电池查询不到数据，请勿注册/登录",
            fontSize = 12.5.sp,
            color = Bad,
            lineHeight = 17.sp,
        )
    }
}

@Composable
fun TokenLoginDialog(onDismiss: () -> Unit, onSwitchToSms: (() -> Unit)? = null) {
    var text by remember { mutableStateOf(AppStore.token) }
    var mobile by remember { mutableStateOf(AppStore.loginMobile) }
    var msg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("token 登录") },
        text = {
            Column {
                ZhibaOnlyNotice()
                Spacer(Modifier.height(10.dp))
                Text("粘贴或输入从小程序抓取的 token，保存后自动刷新。", fontSize = 13.sp, color = Mut)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.trim() },
                    label = { Text("token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it.filter(Char::isDigit).take(11) },
                    label = { Text("手机号（可选，用于显示）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                if (msg.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(msg, color = Bad, fontSize = 13.sp)
                }
                if (onSwitchToSms != null) {
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        TextButton(onClick = onSwitchToSms) { Text("返回短信登录", fontSize = 13.sp, color = Mut) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.length < 8) {
                    msg = "token 长度不对（应是一段 UUID）"
                    return@TextButton
                }
                AppStore.token = text
                if (mobile.length == 11) AppStore.loginMobile = mobile
                RequestLog.entry("token 保存 ${text.take(8)}…")
                BatteryRepository.refresh()
                onDismiss()
            }) { Text("保存并刷新", color = Acc) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/** 智霸电池编号固定位数（防滥用验证码：编号校验通过才开放验证码登录）。 */
internal const val SN_LENGTH = 14

@Composable
fun SmsLoginDialog(onDismiss: () -> Unit, onLoginSuccess: () -> Unit, onSwitchToToken: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var mobile by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var countdown by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    // v0.7.2 防验证码滥用:第一步先填电池编号(14 位校验),通过后才能验证手机号。
    // 引导卡里已填过合法编号时自动跳过第一步。
    // v0.8.0 老设备免编号:本机已绑定过编号时,直接从手机号+验证码开始,不再重复确认编号。
    val hasBoundSn = AppStore.batterySn.length == SN_LENGTH
    var snInput by remember { mutableStateOf(if (hasBoundSn) AppStore.batterySn else "") }
    val snOk = hasBoundSn || snInput.length == SN_LENGTH

    LaunchedEffect(countdown) {
        if (countdown > 0) { delay(1000); countdown -= 1 }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (snOk) "短信登录" else "第一步 · 电池编号") },
        text = {
            Column {
                ZhibaOnlyNotice()
                if (!snOk) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "为防验证码被滥用，先填写电池编号（电池外壳可查），校验通过后再验证手机号。",
                        fontSize = 12.5.sp, color = Mut, lineHeight = 17.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = snInput,
                        onValueChange = { raw ->
                            val v = raw.uppercase().filter { it in 'A'..'Z' || it.isDigit() }.take(SN_LENGTH)
                            snInput = v  // 仅入内存;点「登录」时才持久化,取消即还原
                        },
                        label = { Text("电池编号（14 位字母数字）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("输入满 14 位自动进入下一步", fontSize = 11.5.sp, color = Dim)
                } else {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = mobile,
                        onValueChange = { mobile = it.filter(Char::isDigit).take(11) },
                        label = { Text("手机号") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isDigit).take(6) },
                            label = { Text("验证码") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                if (mobile.length != 11) { status = "请输入 11 位手机号"; return@TextButton }
                                if (countdown > 0) return@TextButton
                                scope.launch {
                                    busy = true
                                    val r = withContext(Dispatchers.IO) { MemberClient().getSmsCode(mobile) }
                                    busy = false
                                    status = if (r.success) { countdown = 60; "验证码已发送" } else (r.message ?: "发送失败")
                                }
                            },
                            enabled = countdown <= 0 && mobile.length == 11 && !busy
                        ) { Text(if (countdown > 0) "${countdown}s" else "获取验证码") }
                    }
                    if (status.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(status, color = if (status.contains("失败") || status.contains("请")) Bad else Mut, fontSize = 13.sp)
                    }
                    if (onSwitchToToken != null) {
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                        ) {
                            TextButton(onClick = onSwitchToToken) { Text("其他登录方式（token）", fontSize = 13.sp, color = Mut) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (snOk) {
                Button(
                    onClick = {
                        if (mobile.length != 11) { status = "请输入 11 位手机号"; return@Button }
                        if (code.length < 4) { status = "请输入验证码"; return@Button }
                        if (!hasBoundSn) AppStore.batterySn = snInput // 新设备编号校验已过,登录确认时持久化;老设备已有编号不覆盖
                        busy = true; status = "登录中…"
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { MemberClient().smsLogin(mobile, code) }
                            busy = false
                            if (r.success && r.token != null) {
                                AppStore.token = r.token
                                AppStore.loginMobile = mobile
                                RequestLog.entry("短信登录成功 token=${r.token.take(8)}… customerId=${r.customerId ?: "-"}")
                                BatteryRepository.refresh()
                                onLoginSuccess()
                            } else {
                                status = "登录失败：${r.message ?: "未知错误"}"
                            }
                        }
                    },
                    enabled = !busy
                ) { Text(if (busy) "登录中…" else "登录") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
