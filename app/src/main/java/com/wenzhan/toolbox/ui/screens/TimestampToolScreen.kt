package com.wenzhan.toolbox.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** v0.8.0 工具页新增：时间戳 ↔ 日期互转（10/13 位自动识别）+ 实时当前值。 */
@Composable
fun TimestampToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).apply { isLenient = false } }

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var tsInput by remember { mutableStateOf("") }
    var tsResult by remember { mutableStateOf("") }
    var tsMsg by remember { mutableStateOf("") }
    var dateInput by remember { mutableStateOf("") }
    var dateResult by remember { mutableStateOf("") }
    var dateMsg by remember { mutableStateOf("") }

    // 实时当前时间戳（每秒刷新）
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }

    fun copy(text: String, what: String, toDateMsg: Boolean = false) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ts", text))
        // 审查 P2-8:复制反馈写进所属分区,不再串区
        if (toDateMsg) dateMsg = "$what 已复制" else tsMsg = "$what 已复制"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Txt)
            }
            Text("时间戳工具", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(14.dp))

        // --- 实时当前值 ---
        OutlinedCard(
            colors = CardDefaults.outlinedCardColors(containerColor = CardBg),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当前时间戳", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { copy(nowMs.toString(), "当前时间戳") }) { Text("复制", fontSize = 12.5.sp, color = Acc) }
                }
                Text(
                    "$nowMs",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Acc,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "毫秒 · ${fmt.format(Date(nowMs))}",
                    fontSize = 12.5.sp, color = Mut,
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // --- 时间戳 → 日期 ---
        Text("时间戳 → 日期", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = tsInput,
                onValueChange = { tsInput = it.filter(Char::isDigit).take(16) },
                label = { Text("输入毫秒或秒级时间戳", fontSize = 12.5.sp) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = Txt, fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    val raw = tsInput.toLongOrNull()
                    if (raw == null || raw <= 0) {
                        tsMsg = "请输入有效的时间戳数字"
                        tsResult = ""
                        return@OutlinedButton
                    }
                    val ms = if (tsInput.length >= 13) raw else raw * 1000 // 秒级自动补毫秒
                    tsResult = fmt.format(Date(ms))
                    tsMsg = ""
                },
                enabled = tsInput.isNotBlank(),
            ) { Text("解析", fontSize = 13.sp, color = Acc) }
        }
        if (tsResult.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { copy(tsResult, "解析结果") },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tsResult,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Txt,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                )
                Text("点按复制", fontSize = 11.5.sp, color = Dim)
            }
        }
        if (tsMsg.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(tsMsg, fontSize = 12.sp, color = Warn)
        }
        Spacer(Modifier.height(16.dp))

        // --- 日期 → 时间戳 ---
        Text("日期 → 时间戳", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = dateInput,
                onValueChange = { dateInput = it },
                label = { Text("yyyy-MM-dd HH:mm:ss", fontSize = 12.5.sp) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = Txt, fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    // 审查 P2-7:lenient 关闭后仍先做完整格式预校验(防 2026-02-30 滚动等静默错误)
                    val ok = Regex("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$").matches(dateInput.trim())
                    val r = if (!ok) null else runCatching {
                        val d = fmt.parse(dateInput.trim())
                        d?.time
                    }.getOrNull()
                    if (r == null) {
                        dateMsg = "格式不对：按 yyyy-MM-dd HH:mm:ss 输入"
                        dateResult = ""
                        return@OutlinedButton
                    }
                    dateResult = r.toString()
                    dateMsg = ""
                },
                enabled = dateInput.isNotBlank(),
            ) { Text("转换", fontSize = 13.sp, color = Acc) }
        }
        if (dateResult.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { copy(dateResult, "转换结果") },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$dateResult ms",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Txt,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                )
                Text("点按复制", fontSize = 11.5.sp, color = Dim)
            }
        }
        if (dateMsg.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(dateMsg, fontSize = 12.sp, color = Warn)
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "说明：时间戳支持 10 位（秒）与 13 位（毫秒），自动识别；结果点按即复制。",
            fontSize = 11.5.sp, color = Dim, lineHeight = 16.sp,
        )
    }
}
