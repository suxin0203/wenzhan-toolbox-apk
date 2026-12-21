package com.wenzhan.toolbox.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Base64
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
import kotlinx.coroutines.delay
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn

/** v0.8.0 工具页新增：Base64 编解码（UTF-8；解码失败给出可读提示）。 */
@Composable
fun Base64ToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("") } // encode / decode
    var msg by remember { mutableStateOf("") }

    fun encode() {
        output = runCatching {
            Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }.getOrElse { "" }
        mode = "编码"
        msg = if (output.isEmpty()) "编码失败" else "已编码 ${input.length} 字符 → ${output.length} 字符"
    }

    fun decode() {
        val cleaned = input.trim().replace("\n", "").replace("\r", "")
        // 黑盒实测:安卓解码器会跳过非法字符(@@@ 静默成功),先做字母表预校验
        val alphabetOk = cleaned.isNotEmpty() && cleaned.all {
            it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=' || it == '-' || it == '_'
        }
        if (!alphabetOk) {
            output = ""
            mode = "解码"
            msg = "解码失败：输入包含非 Base64 字符"
            return
        }
        // 审查 P1-2:标准失败后再试 URL-Safe 变体(JWT/部分 API 常见),与说明文案一致
        val r = runCatching {
            String(Base64.decode(cleaned, Base64.DEFAULT), Charsets.UTF_8)
        }.recoverCatching {
            String(
                Base64.decode(cleaned, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                Charsets.UTF_8,
            )
        }
        output = r.getOrDefault("")
        mode = "解码"
        msg = if (r.isSuccess) "已解码 ${input.length} 字符 → ${output.length} 字符"
        else "解码失败：不是合法的 Base64 内容"
    }

    fun copyOut() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("base64", output))
        msg = "已复制到剪贴板"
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
            Text("Base64 工具", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(14.dp))

        Text("输入", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                msg = ""
            },
            placeholder = { Text("要编码的文本，或要解码的 Base64 内容", fontSize = 13.sp, color = Dim) },
            minLines = 4,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = Txt, fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { encode() }, enabled = input.isNotBlank(), modifier = Modifier.weight(1f)) {
                Text("编码 ▸", fontSize = 14.sp)
            }
            OutlinedButton(onClick = { decode() }, enabled = input.isNotBlank(), modifier = Modifier.weight(1f)) {
                Text("◂ 解码", fontSize = 14.sp, color = Acc)
            }
        }
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (mode.isEmpty()) "结果" else "结果（$mode）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
            Spacer(Modifier.weight(1f))
            if (output.isNotEmpty()) {
                // 黑盒实测:复制无反馈,改为 2s 已复制态
                var copied by remember { mutableStateOf(false) }
                LaunchedEffect(copied) {
                    if (copied) {
                        kotlinx.coroutines.delay(2000)
                        copied = false
                    }
                }
                TextButton(onClick = {
                    copyOut()
                    copied = true
                }) { Text(if (copied) "✓ 已复制" else "复制", fontSize = 13.sp, color = Acc) }
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedCard(
            colors = CardDefaults.outlinedCardColors(containerColor = CardBg),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                output.ifEmpty { "编码/解码结果会显示在这里" },
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = if (output.isEmpty()) Dim else Txt,
                modifier = Modifier.padding(12.dp).fillMaxWidth(),
            )
        }
        if (msg.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(msg, fontSize = 12.5.sp, color = if (msg.contains("失败")) Warn else Acc)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "说明：编码/解码按 UTF-8 处理；解码兼容标准与 URL-Safe 变体，自动忽略换行。",
            fontSize = 11.5.sp, color = Dim, lineHeight = 16.sp,
        )
    }
}
