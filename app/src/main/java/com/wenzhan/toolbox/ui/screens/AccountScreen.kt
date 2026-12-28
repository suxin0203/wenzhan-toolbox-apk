package com.wenzhan.toolbox.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.components.InfoDot
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzDialog
import com.wenzhan.toolbox.ui.components.WzDivider
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzKV
import com.wenzhan.toolbox.ui.components.WzLabel
import com.wenzhan.toolbox.ui.components.WzLink
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import kotlinx.coroutines.delay

/**
 * 智霸账户（原型 scr-account，跟着电池走）：从首页右上角人像进入。
 * 登录态 / 复制 Token / 切换账号 / 退出登录 / 电池编号 / 自动刷新间隔 / 保存（二次确认）。
 */
@Composable
fun AccountScreen(onBack: () -> Unit, onOpenLogin: (Boolean) -> Unit = {}) {
    val state by BatteryRepository.state.collectAsStateWithLifecycle()
    var sn by remember { mutableStateOf(AppStore.batterySn) }
    var intervalText by remember { mutableStateOf(AppStore.intervalSec.toString()) }
    var savedHint by remember { mutableStateOf("") }
    var tokenSet by remember { mutableStateOf(AppStore.token.isNotEmpty()) }
    var showSaveConfirm by remember { mutableStateOf(false) }
    var copiedToken by remember { mutableStateOf(false) }
    val tokenValid = tokenSet && !state.expired && AppStore.token.isNotEmpty()
    val ctx = LocalContext.current

    LaunchedEffect(savedHint) {
        if (savedHint.isNotEmpty()) { delay(2000); savedHint = "" }
    }
    LaunchedEffect(copiedToken) {
        if (copiedToken) { delay(2000); copiedToken = false }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(
            title = "智霸账户", subtitle = "仅智霸联网查询需要登录", onBack = onBack,
            actions = { WzPill(if (tokenValid) "已登录" else "未登录", tone = if (tokenValid) WzTone.Acc else WzTone.Mute) },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            if (!tokenValid) {
                // ===== 未登录态 =====
                WzCard(padding = 20.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("未登录", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
                        Text("登录后可查询智霸锂电电量、控制电池", fontSize = 11.5.sp, color = Mut, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(12.dp))
                        WzBtn("短信登录 / Token 登录", onClick = { onOpenLogin(false) }, block = true)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            WzLink("Token 登录", onClick = { onOpenLogin(true) })
                        }
                    }
                }
            } else {
                // ===== 已登录态 =====
                WzCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val m = AppStore.loginMobile
                            Text(
                                if (m.length == 11) m.take(3) + "****" + m.takeLast(4) else AppStore.token.take(8) + "…",
                                fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = if (m.length == 11) null else Mono,
                            )
                            Text("token 已保存 · 后台失效会自动降级为未登录", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 3.dp))
                        }
                        WzBtn(
                            if (copiedToken) "✓ 已复制" else "复制 Token",
                            onClick = {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("token", AppStore.token))
                                copiedToken = true
                            },
                            small = true, kind = WzBtnKind.Line,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WzBtn("切换账号（短信登录）", onClick = { onOpenLogin(false) }, modifier = Modifier.weight(1f), small = true, kind = WzBtnKind.Line)
                        WzBtn("退出登录", onClick = {
                            AppStore.token = ""
                            tokenSet = false
                            BatteryRepository.refresh()
                        }, modifier = Modifier.weight(1f), small = true, kind = WzBtnKind.Ghost)
                    }
                }
                Spacer(Modifier.height(12.dp))
                WzLabel("电池编号（14 位）")
                WzField(
                    value = sn,
                    onValueChange = { sn = it.uppercase().filter { ch -> ch in 'A'..'Z' || ch.isDigit() }.take(14) },
                    placeholder = "电池编号", mono = true, unit = "${sn.length} / 14",
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WzLabel("自动刷新间隔")
                    InfoDot("默认 60 秒，可填 15 ~ 3600 秒。页面、常驻通知监控与悬浮胶囊共用这一间隔。")
                }
                WzField(
                    value = intervalText,
                    onValueChange = { raw -> intervalText = raw.filter(Char::isDigit).take(4) },
                    mono = true, unit = "秒 · 15 ~ 3600", keyboardType = KeyboardType.Number,
                )
                Spacer(Modifier.height(12.dp))
                WzCard(tight = true) {
                    WzKV("登录方式", if (AppStore.loginMobile.length == 11) "短信验证码" else "Token")
                    WzDivider()
                    WzKV("登录状态", "有效", valueColor = Acc)
                    WzDivider()
                    WzKV("自动刷新", "${intervalText.ifBlank { "60" }} 秒", mono = true)
                }
                if (savedHint.isNotEmpty()) {
                    Text(
                        (if (savedHint == "已保存") "✓ " else "") + savedHint,
                        color = if (savedHint == "已保存") Acc else com.wenzhan.toolbox.ui.theme.Bad,
                        fontSize = 12.5.sp, modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                WzBtn("保存设置", onClick = { showSaveConfirm = true }, block = true)
            }
        }
    }

    if (showSaveConfirm) {
        WzDialog(
            title = "确认保存电池设置",
            body = "电池编号：${sn.ifBlank { "（空）" }}\n刷新间隔：${intervalText.ifBlank { "60" }} 秒",
            confirmText = "确认",
            onConfirm = {
                val trimmedSn = sn.trim()
                if (trimmedSn.isEmpty()) {
                    savedHint = "编号不能为空"
                } else {
                    AppStore.batterySn = trimmedSn
                    sn = trimmedSn
                    // 间隔收敛到 15..3600，并把收敛后的值回写输入框（留空按 60 秒保存）
                    val sec = (intervalText.toIntOrNull() ?: 60).coerceIn(15, 3600)
                    AppStore.intervalSec = sec
                    intervalText = sec.toString()
                    savedHint = "已保存"
                    BatteryRepository.refresh()
                }
                showSaveConfirm = false
            },
            onDismiss = { showSaveConfirm = false },
        )
    }
}
