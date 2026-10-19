package com.wenzhan.toolbox.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.wenzhan.toolbox.core.lock.LockAlgo
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LockScreen(activity: ComponentActivity, onBack: () -> Unit) {
    val context = LocalContext.current
    var nextIndex by remember { mutableStateOf(AppStore.nextIndex) }
    var managerPwd by remember { mutableStateOf(AppStore.managerPassword) }
    var pwdInput by remember { mutableStateOf("") }
    var shownPwd by remember { mutableStateOf("••••••••") }
    var copiedLeft by remember { mutableStateOf(0) }
    var history by remember { mutableStateOf(AppStore.lockHistory) }
    var message by remember { mutableStateOf("") }

    // 剪贴板 60 秒自动清除倒计时
    LaunchedEffect(copiedLeft) {
        if (copiedLeft > 0) {
            delay(1000)
            copiedLeft -= 1
            if (copiedLeft == 0) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("", ""))
                shownPwd = "••••••••"
            } else {
                shownPwd = shownPwd // 保持
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("门锁密码", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(8.dp))

        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${AppStore.lockName} · 管理员密码已加密保存", color = Mut, fontSize = 11.5.sp)
                    Text("下一序号 $nextIndex", color = Warn, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    shownPwd,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Txt,
                    letterSpacing = 2.sp,
                    maxLines = 1,
                )
                if (copiedLeft > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text("已复制 · ${copiedLeft}s 后自动清除", color = Warn, fontSize = 11.5.sp)
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        // 防崩溃：序号强制收敛到 0..99（BUG清单 #1 教训），异常全部就地转提示
                        val idx = ((nextIndex % 100) + 100) % 100
                        nextIndex = idx
                        if (managerPwd.isEmpty()) {
                            message = "请先设置管理员密码"
                            return@Button
                        }
                        authenticate(activity) {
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
                    modifier = Modifier.fillMaxWidth()
                ) { Text("生成临时密码") }
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(message, color = Bad, fontSize = 11.5.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("序号管理", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                if (managerPwd.isEmpty()) {
                    Text("首次使用：设置管理员密码（6-12 位数字，与门锁小程序一致）", color = Mut, fontSize = 11.5.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pwdInput,
                        onValueChange = { pwdInput = it.filter(Char::isDigit).take(12) },
                        label = { Text("管理员密码") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        try {
                            LockAlgo.managerKey(pwdInput) // 校验格式
                        } catch (t: Throwable) {
                            message = "密码格式不正确：${t.message ?: "须为 6-12 位数字"}"
                            return@OutlinedButton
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
                    }, modifier = Modifier.fillMaxWidth()) { Text("保存密码") }
                } else {
                    Text("下一次生成序号（0–99 循环，只能前进）", color = Mut, fontSize = 11.5.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = nextIndex.toString(),
                        onValueChange = { nextIndex = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 0 },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        AppStore.nextIndex = nextIndex
                        nextIndex = AppStore.nextIndex // 收敛后的 0..99 值回写显示
                    }, modifier = Modifier.fillMaxWidth()) { Text("校准序号") }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("最近记录", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                val arr = runCatching { JSONArray(history) }.getOrDefault(JSONArray())
                if (arr.length() == 0) Text("暂无记录", color = Mut, fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp))
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(item.optString("pwd", ""), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Txt)
                            Text(
                                "count ${item.optInt("count")} · ${item.optString("time")}",
                                fontSize = 10.5.sp, color = Mut
                            )
                        }
                        val status = when {
                            item.optString("status").isNotEmpty() -> item.optString("status")
                            item.optBoolean("used") -> "used" // 兼容旧数据
                            else -> ""
                        }
                        if (status.isEmpty()) {
                            Row {
                                Text(
                                    "✓已使用",
                                    color = Acc, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        item.put("status", "used")
                                        arr.put(i, item)
                                        AppStore.lockHistory = arr.toString()
                                        history = arr.toString()
                                    }.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                                Text(
                                    "✗无效",
                                    color = Mut, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        item.put("status", "invalid")
                                        arr.put(i, item)
                                        AppStore.lockHistory = arr.toString()
                                        history = arr.toString()
                                    }.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        } else if (status == "used") {
                            Text("已使用", color = Acc, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("无效", color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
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

private fun authenticate(context: Context, onSuccess: () -> Unit) {
    if (!com.wenzhan.toolbox.core.lock.BiometricGate.canAuth(context)) {
        onSuccess()
        return
    }
    val executor = ContextCompat.getMainExecutor(context)
    com.wenzhan.toolbox.core.lock.BiometricGate.authenticate(
        context, executor,
        title = "门锁密码",
        subtitle = "验证后生成并复制临时密码",
    ) { success ->
        if (success) onSuccess()
        // 取消/失败：不生成，用户可再点
    }
}
