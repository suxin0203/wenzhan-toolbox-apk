package com.wenzhan.toolbox.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wenzhan.toolbox.core.lock.LockAlgo
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzRow
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Num
import com.wenzhan.toolbox.ui.theme.Surface2
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 把 8 位密码显示成「7391 0482」；占位点保持原样 */
private fun fmtPwd(p: String): String = if (p.length == 8 && p.all(Char::isDigit)) p.chunked(4).joinToString(" ") else p

@Composable
fun LockScreen(activity: ComponentActivity, onBack: () -> Unit) {
    val context = LocalContext.current
    var nextIndex by remember { mutableStateOf(((AppStore.nextIndex % 100) + 100) % 100) }
    var managerPwd by remember { mutableStateOf(AppStore.managerPassword) }
    var pwdInput by remember { mutableStateOf("") }
    var shownPwd by remember { mutableStateOf("••••••••") }
    var copiedLeft by remember { mutableStateOf(0) }
    var history by remember { mutableStateOf(AppStore.lockHistory) }
    var message by remember { mutableStateOf("") }
    var seqOpen by remember { mutableStateOf(false) }
    val biometryReady = com.wenzhan.toolbox.core.lock.BiometricGate.canAuth(context)

    // 剪贴板 60 秒自动清除倒计时
    LaunchedEffect(copiedLeft) {
        if (copiedLeft > 0) {
            delay(1000)
            copiedLeft -= 1
            if (copiedLeft == 0) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("", ""))
                shownPwd = "••••••••"
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(
            title = "门锁密码",
            subtitle = "${AppStore.lockName} · 管理员密码已加密保存",
            onBack = onBack,
            actions = { WzPill("下一序号 $nextIndex", tone = WzTone.Warn) },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            // ===== 密码卡 =====
            WzCard(padding = 14.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val isDots = shownPwd.contains("•")
                    Text(
                        fmtPwd(shownPwd),
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        fontFamily = Mono,
                        fontWeight = FontWeight.Bold,
                        color = if (isDots) Dim else Num,
                        letterSpacing = if (isDots) 3.sp else 5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    // 倒计时进度条
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Surface2)) {
                        val frac = (copiedLeft.coerceIn(0, 60)) / 60f
                        if (frac > 0f) {
                            Box(Modifier.fillMaxWidth(frac).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Acc))
                        }
                    }
                    Text(
                        if (copiedLeft > 0) "已复制 · ${copiedLeft} s 后自动清除" else "点下方按钮生成并复制到剪贴板",
                        fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        color = if (copiedLeft > 0) Acc else Dim,
                        modifier = Modifier.padding(top = 7.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    WzBtn(
                        "生成临时密码",
                        block = true,
                        onClick = {
                            // 防崩溃：序号强制收敛到 0..99（BUG清单 #1 教训），异常全部就地转提示
                            val idx = ((nextIndex % 100) + 100) % 100
                            nextIndex = idx
                            if (managerPwd.isEmpty()) {
                                message = "请先设置管理员密码"
                                return@WzBtn
                            }
                            authenticate(activity, onError = { message = it }) {
                                try {
                                    generate(managerPwd, idx, context) { pwd, idxAfter ->
                                        shownPwd = pwd
                                        nextIndex = idxAfter
                                        copiedLeft = 60
                                        history = AppStore.lockHistory
                                        message = ""
                                    }
                                } catch (t: Throwable) {
                                    message = "生成失败：${t.message ?: t.javaClass.simpleName}"
                                }
                            }
                        },
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(if (biometryReady) "生成前需指纹或锁屏验证" else "点按钮生成并复制", fontSize = 11.5.sp, color = Dim)
                    if (message.isNotEmpty()) {
                        Text(message, color = Bad, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            WzSecTitle("最近记录", trailing = "最多 20 条")
            Spacer(Modifier.height(8.dp))

            // ===== 最近记录 =====
            val arr = runCatching { JSONArray(history) }.getOrDefault(JSONArray())
            if (arr.length() == 0) {
                WzCard(tight = true) {
                    Text("暂无记录", color = Mut, fontSize = 12.5.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), textAlign = TextAlign.Center)
                }
            }
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val status = when {
                    item.optString("status").isNotEmpty() -> item.optString("status")
                    item.optBoolean("used") -> "used"
                    else -> ""
                }
                WzRow(
                    title = fmtPwd(item.optString("pwd", "")),
                    sub = "count ${item.optInt("count")} · ${item.optString("time")}",
                    modifier = Modifier.padding(bottom = 8.dp),
                    end = {
                        when (status) {
                            "used" -> WzPill("已使用", tone = WzTone.Mute)
                            "invalid" -> WzPill("无效", tone = WzTone.Bad)
                            else -> {
                                WzBtn("已使用", onClick = {
                                    item.put("status", "used"); arr.put(i, item)
                                    AppStore.lockHistory = arr.toString(); history = arr.toString()
                                }, small = true, kind = WzBtnKind.Line)
                                WzBtn("无效", onClick = {
                                    item.put("status", "invalid"); arr.put(i, item)
                                    AppStore.lockHistory = arr.toString(); history = arr.toString()
                                }, small = true, kind = WzBtnKind.Line)
                            }
                        }
                    },
                )
            }

            Spacer(Modifier.height(6.dp))
            // ===== 序号管理（折叠）=====
            WzCard(flat = true, padding = 0.dp) {
                Row(
                    Modifier.fillMaxWidth().clickable { seqOpen = !seqOpen }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("序号管理（校准下一序号）", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Mut, modifier = Modifier.weight(1f))
                    Icon(if (seqOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = Mut, modifier = Modifier.width(18.dp))
                }
                AnimatedVisibility(seqOpen) {
                    Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                        if (managerPwd.isEmpty()) {
                            WzField(
                                value = pwdInput,
                                onValueChange = { pwdInput = it.filter(Char::isDigit).take(12) },
                                placeholder = "管理员密码（6-12 位数字）",
                                mono = true, keyboardType = KeyboardType.NumberPassword,
                            )
                            Spacer(Modifier.height(8.dp))
                            WzBtn("保存密码", kind = WzBtnKind.Line, block = true, onClick = {
                                try {
                                    LockAlgo.managerKey(pwdInput)
                                } catch (t: Throwable) {
                                    message = "密码格式不正确：${t.message ?: "须为 6-12 位数字"}"
                                    return@WzBtn
                                }
                                try {
                                    AppStore.managerPassword = pwdInput
                                    managerPwd = pwdInput
                                    pwdInput = ""
                                    message = ""
                                    RequestLog.entry("门锁管理员密码已保存(加密)")
                                } catch (t: Throwable) {
                                    message = "保存失败(加密存储)：${t.message ?: t.javaClass.simpleName}"
                                }
                            })
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WzField(
                                    value = nextIndex.toString(),
                                    onValueChange = { nextIndex = it.filter(Char::isDigit).take(2).toIntOrNull() ?: 0 },
                                    modifier = Modifier.weight(1f), mono = true, keyboardType = KeyboardType.Number,
                                )
                                WzBtn("校准序号", kind = WzBtnKind.Line, onClick = {
                                    AppStore.nextIndex = nextIndex
                                    nextIndex = AppStore.nextIndex
                                })
                            }
                        }
                        Text("0–99 只能前进", fontSize = 11.5.sp, color = Dim, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }
    }
}

private fun generate(managerPwd: String, nextIndex: Int, context: Context, onDone: (String, Int) -> Unit) {
    if (managerPwd.isEmpty()) return
    val random = (0..999).random()
    val result = LockAlgo.generate(managerPwd, nextIndex, random)
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("tempPwd", result.password))
    // 推进序号并落历史
    AppStore.nextIndex = (nextIndex + 1) % 100
    val arr = runCatching { JSONArray(AppStore.lockHistory) }.getOrDefault(JSONArray())
    val item = JSONObject()
        .put("pwd", result.password)
        .put("count", nextIndex)
        .put("time", SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date()))
        .put("used", false)
        .put("status", "")
    val newArr = JSONArray()
    newArr.put(item)
    for (i in 0 until minOf(arr.length(), 19)) newArr.put(arr.getJSONObject(i))
    AppStore.lockHistory = newArr.toString()
    RequestLog.entry("门锁生成 count=$nextIndex random=$random password=${result.password.take(8)}…")
    onDone(result.password, (nextIndex + 1) % 100)
}

private fun authenticate(context: Context, onError: (String) -> Unit = {}, onSuccess: () -> Unit) {
    if (!com.wenzhan.toolbox.core.lock.BiometricGate.canAuth(context)) {
        onSuccess()
        return
    }
    val executor = ContextCompat.getMainExecutor(context)
    com.wenzhan.toolbox.core.lock.BiometricGate.authenticate(
        context, executor,
        title = "门锁密码",
        subtitle = "验证后生成并复制临时密码",
    ) { success, reason ->
        if (success) onSuccess()
        else if (reason != null) onError(reason)
        // 取消：不生成、不打扰，用户可再点
    }
}
