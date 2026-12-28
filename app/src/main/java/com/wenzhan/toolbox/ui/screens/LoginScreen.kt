package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.core.battery.MemberClient
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzLabel
import com.wenzhan.toolbox.ui.components.WzLink
import com.wenzhan.toolbox.ui.components.WzWarnBox
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 智霸电池编号固定位数（防滥用验证码：编号校验通过才开放验证码登录）。 */
internal const val SN_LENGTH = 14

/**
 * 登录智霸账户（原型 scr-login）：两步验证 · 防验证码滥用。
 * 第 1 步填 14 位电池编号 → 第 2 步手机号 + 验证码；可切 Token 登录。
 */
@Composable
fun LoginScreen(onBack: () -> Unit, onLoggedIn: () -> Unit, startToken: Boolean = false) {
    val scope = rememberCoroutineScope()
    // 0 电池编号 / 1 短信登录 / 2 Token 登录
    // 已绑定编号时直接进第 2 步（与原型「切换账号」一致）
    var panel by remember { mutableIntStateOf(if (startToken) 2 else if (AppStore.batterySn.length == SN_LENGTH) 1 else 0) }
    var snInput by remember { mutableStateOf(if (AppStore.batterySn.length == SN_LENGTH) AppStore.batterySn else "") }
    var mobile by remember { mutableStateOf(if (AppStore.loginMobile.length == 11) AppStore.loginMobile else "") }
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf(AppStore.token) }
    var tokenMobile by remember { mutableStateOf(AppStore.loginMobile) }
    var tokenMsg by remember { mutableStateOf("") }

    LaunchedEffect(countdown) {
        if (countdown > 0) { delay(1000); countdown -= 1 }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "登录智霸账户", subtitle = "两步验证 · 防验证码滥用", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            WzWarnBox("仅支持「智霸锂电」电池\n其他品牌电池查询不到数据，请勿注册 / 登录")
            Spacer(Modifier.height(14.dp))

            when (panel) {
                0 -> {
                    // ===== 第 1 步：电池编号 =====
                    Text("先填电池编号", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
                    Text(
                        "为防验证码被滥用，先校验编号（电池外壳可查），通过后再验证手机号。",
                        fontSize = 11.5.sp, lineHeight = 17.sp, color = Mut, modifier = Modifier.padding(top = 6.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    WzLabel("电池编号（14 位）")
                    WzField(
                        value = snInput,
                        onValueChange = { raw ->
                            snInput = raw.uppercase().filter { it in 'A'..'Z' || it.isDigit() }.take(SN_LENGTH)
                        },
                        placeholder = "输入 14 位电池编号", mono = true, unit = "${snInput.length} / $SN_LENGTH",
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("只允许大写字母与数字；自动转大写，最多 14 位。", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(horizontal = 3.dp))
                    Spacer(Modifier.height(18.dp))
                    WzBtn("下一步 · 短信登录", block = true, enabled = snInput.length == SN_LENGTH, onClick = {
                        // 仅暂存内存，登录成功后才写入 AppStore（中途退出/失败不改变已绑定编号）
                        status = ""
                        panel = 1
                    })
                }

                1 -> {
                    // ===== 第 2 步：手机号 + 验证码 =====
                    val sn = snInput.ifBlank { AppStore.batterySn }
                    WzCard(flat = true, tight = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "已绑定编号 ${if (sn.length == SN_LENGTH) sn.take(3) + " **** " + sn.takeLast(3) else sn}，无需再填",
                                fontSize = 11.5.sp, color = Mut, modifier = Modifier.weight(1f),
                            )
                            WzLink("更换", onClick = { status = ""; panel = 0 })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    WzLabel("手机号")
                    WzField(
                        value = mobile,
                        onValueChange = { mobile = it.filter(Char::isDigit).take(11) },
                        placeholder = "11 位手机号", mono = true, keyboardType = KeyboardType.Phone,
                    )
                    Spacer(Modifier.height(12.dp))
                    WzLabel("验证码")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WzField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isDigit).take(6) },
                            placeholder = "6 位验证码", mono = true, keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f),
                        )
                        WzBtn(
                            if (countdown > 0) "${countdown}s" else "获取验证码",
                            kind = WzBtnKind.Line,
                            enabled = countdown <= 0 && mobile.length == 11 && !busy,
                            onClick = {
                                if (mobile.length != 11) { status = "请输入 11 位手机号"; return@WzBtn }
                                if (countdown > 0) return@WzBtn
                                scope.launch {
                                    busy = true
                                    val r = withContext(Dispatchers.IO) { MemberClient().getSmsCode(mobile) }
                                    busy = false
                                    status = if (r.success) { countdown = 60; "验证码已发送" } else (r.message?.takeIf { it.isNotBlank() } ?: "发送失败")
                                }
                            },
                        )
                    }
                    if (status.isNotEmpty()) {
                        Text(status, fontSize = 12.sp, color = if (status.contains("失败") || status.contains("请")) Bad else Acc, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    WzBtn(
                        if (busy) "登录中…" else "登录", block = true, enabled = !busy,
                        onClick = {
                            if (mobile.length != 11) { status = "请输入 11 位手机号"; return@WzBtn }
                            if (code.length < 4) { status = "请输入验证码"; return@WzBtn }
                            busy = true; status = "登录中…"
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { MemberClient().smsLogin(mobile, code) }
                                busy = false
                                if (r.success && r.token != null) {
                                    if (snInput.length == SN_LENGTH) AppStore.batterySn = snInput
                                    AppStore.token = r.token
                                    AppStore.loginMobile = mobile
                                    RequestLog.entry("短信登录成功 token=${r.token.take(8)}… customerId=${r.customerId ?: "-"}")
                                    BatteryRepository.refresh()
                                    onLoggedIn()
                                } else {
                                    status = "登录失败：${r.message?.takeIf { it.isNotBlank() } ?: "未知错误"}"
                                }
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        WzLink("其他登录方式（Token）", onClick = { panel = 2; tokenMsg = "" })
                    }
                }

                else -> {
                    // ===== Token 登录 =====
                    Text("Token 登录", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
                    Text("粘贴或输入从小程序抓取的 token，保存后自动刷新。", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 5.dp))
                    Spacer(Modifier.height(12.dp))
                    WzLabel("Token")
                    WzField(token, onValueChange = { token = it.trim() }, placeholder = "粘贴 token（一段 UUID）", mono = true)
                    Spacer(Modifier.height(12.dp))
                    WzLabel("手机号（选填，仅用于展示）")
                    WzField(
                        tokenMobile,
                        onValueChange = { tokenMobile = it.filter(Char::isDigit).take(11) },
                        placeholder = "11 位手机号", mono = true, keyboardType = KeyboardType.Phone,
                    )
                    if (tokenMsg.isNotEmpty()) {
                        Text(tokenMsg, fontSize = 12.sp, color = Bad, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    WzBtn("保存并刷新", block = true, onClick = {
                        if (token.length < 8) { tokenMsg = "token 长度不对（应是一段 UUID）"; return@WzBtn }
                        AppStore.token = token
                        if (tokenMobile.length == 11) AppStore.loginMobile = tokenMobile
                        RequestLog.entry("token 保存 ${token.take(8)}…")
                        BatteryRepository.refresh()
                        onLoggedIn()
                    })
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        WzLink("返回短信登录", onClick = {
                            status = ""
                            // 尚未绑定编号时回第 1 步填编号，而不是直接进第 2 步
                            panel = if (snInput.ifBlank { AppStore.batterySn }.length == SN_LENGTH) 1 else 0
                        })
                    }
                }
            }
        }
    }
}
