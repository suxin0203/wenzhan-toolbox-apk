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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzLabel
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import kotlinx.coroutines.delay

/** Base64 编解码（UTF-8；解码失败给出可读提示；兼容 URL-Safe）。 */
@Composable
fun Base64ToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("") } // encode / decode
    var msg by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) { delay(2000); copied = false }
    }

    fun encode() {
        output = runCatching {
            Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }.getOrElse { "" }
        mode = "编码"
        copied = false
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
            copied = false
            msg = "解码失败：输入包含非 Base64 字符"
            return
        }
        if (cleaned.none { it != '=' }) {
            output = ""
            mode = "解码"
            copied = false
            msg = "解码失败：不是合法的 Base64 内容"
            return
        }
        // 含 -/_ 时直接用 URL-Safe 解码器（安卓 DEFAULT 解码器会静默跳过非法字符，标准失败再回退的写法对 URL-Safe 无效）
        val urlSafe = cleaned.any { it == '-' || it == '_' }
        val r = if (urlSafe) {
            runCatching {
                String(Base64.decode(cleaned, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
            }.recoverCatching {
                String(
                    Base64.decode(cleaned, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                    Charsets.UTF_8,
                )
            }
        } else {
            runCatching {
                String(Base64.decode(cleaned, Base64.DEFAULT), Charsets.UTF_8)
            }.recoverCatching {
                String(
                    Base64.decode(cleaned, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                    Charsets.UTF_8,
                )
            }
        }
        output = r.getOrDefault("")
        mode = "解码"
        copied = false
        msg = if (r.isSuccess) "已解码 ${input.length} 字符 → ${output.length} 字符"
        else "解码失败：不是合法的 Base64 内容"
    }

    fun copyOut() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("base64", output))
        msg = "已复制到剪贴板"
        copied = true
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "Base64 工具", subtitle = "UTF-8 · 兼容 URL-Safe", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            // ===== 输入卡 =====
            WzCard {
                WzLabel("输入")
                WzField(
                    value = input,
                    onValueChange = {
                        input = it
                        msg = ""
                        output = ""
                        mode = ""
                        copied = false
                    },
                    placeholder = "要编码的文本，或要解码的 Base64 内容",
                    singleLine = false, mono = true, minHeight = 108.dp,
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WzBtn("编码", onClick = { encode() }, modifier = Modifier.weight(1f), enabled = input.isNotBlank())
                    WzBtn("解码", onClick = { decode() }, modifier = Modifier.weight(1f), kind = WzBtnKind.Line, enabled = input.isNotBlank())
                    WzBtn(if (copied) "✓ 已复制" else "复制", onClick = { copyOut() }, modifier = Modifier.weight(1f), kind = WzBtnKind.Line, enabled = output.isNotEmpty())
                }
            }
            Spacer(Modifier.height(10.dp))
            // ===== 结果卡 =====
            WzCard {
                Text(if (mode.isEmpty()) "结果" else "结果（$mode）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Mut)
                Spacer(Modifier.height(6.dp))
                Text(
                    output.ifEmpty { "（点「编码」或「解码」）" },
                    fontSize = 13.sp, lineHeight = 19.sp,
                    fontFamily = Mono, color = if (output.isEmpty()) Dim else Txt,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (msg.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(msg, fontSize = 12.sp, color = if (msg.contains("失败")) Warn else Acc)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "编码 / 解码按 UTF-8 处理；解码兼容标准与 URL-Safe 变体，自动忽略换行。",
                fontSize = 11.5.sp, color = Mut, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}
