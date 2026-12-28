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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 时间戳 ↔ 日期互转（10/13 位自动识别）+ 实时当前值。 */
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
    var copiedNow by remember { mutableStateOf(false) }

    // 实时当前时间戳（每秒刷新）
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }
    LaunchedEffect(copiedNow) {
        if (copiedNow) { delay(2000); copiedNow = false }
    }

    fun copyText(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ts", text))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "时间戳工具", subtitle = "秒 / 毫秒 ↔ 日期", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            // ===== 当前时间戳 =====
            WzCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当前时间戳（毫秒）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Mut, modifier = Modifier.weight(1f))
                    WzBtn(
                        if (copiedNow) "✓ 已复制" else "复制",
                        onClick = { copyText(nowMs.toString()); copiedNow = true },
                        small = true, kind = WzBtnKind.Line,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("$nowMs", fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono)
                Text(fmt.format(Date(nowMs)), fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.height(10.dp))

            // ===== 时间戳 → 日期 =====
            WzCard {
                WzLabel("时间戳 → 日期")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WzField(
                        value = tsInput,
                        onValueChange = { raw ->
                            tsInput = raw.filter(Char::isDigit).take(16)
                            tsMsg = ""
                            tsResult = ""
                        },
                        placeholder = "10 位秒 / 13 位毫秒",
                        modifier = Modifier.weight(1f), mono = true, keyboardType = KeyboardType.Number,
                    )
                    WzBtn("转换", kind = WzBtnKind.Line, enabled = tsInput.isNotBlank(), onClick = {
                        val raw = tsInput.toLongOrNull()
                        if (raw == null || raw <= 0) {
                            tsMsg = "请输入有效的时间戳数字"
                            tsResult = ""
                            return@WzBtn
                        }
                        val ms = if (tsInput.length >= 13) raw else raw * 1000 // 秒级自动补毫秒
                        tsResult = fmt.format(Date(ms))
                        tsMsg = ""
                    })
                }
                Spacer(Modifier.height(8.dp))
                if (tsResult.isNotEmpty()) {
                    Text(
                        tsResult, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono,
                        modifier = Modifier.fillMaxWidth().clickable { copyText(tsResult); tsMsg = "解析结果 已复制" }.padding(vertical = 2.dp),
                    )
                    Text("点按即复制", fontSize = 11.5.sp, color = Dim)
                } else {
                    Text("结果会显示在这里，点按即复制", fontSize = 11.5.sp, color = Dim)
                }
                if (tsMsg.isNotEmpty()) {
                    Text(tsMsg, fontSize = 12.sp, color = if (tsMsg.contains("已复制")) Acc else Warn, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.height(10.dp))

            // ===== 日期 → 时间戳 =====
            WzCard {
                WzLabel("日期 → 时间戳")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WzField(
                        value = dateInput,
                        onValueChange = { dateInput = it; dateMsg = ""; dateResult = "" },
                        placeholder = "yyyy-MM-dd HH:mm:ss",
                        modifier = Modifier.weight(1f), mono = true,
                    )
                    WzBtn("转换", kind = WzBtnKind.Line, enabled = dateInput.isNotBlank(), onClick = {
                        // 审查 P2-7:lenient 关闭后仍先做完整格式预校验(防 2026-02-30 滚动等静默错误)
                        val ok = Regex("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$").matches(dateInput.trim())
                        val r = if (!ok) null else runCatching {
                            val d = fmt.parse(dateInput.trim())
                            d?.time
                        }.getOrNull()
                        if (r == null) {
                            dateMsg = "格式不对：按 yyyy-MM-dd HH:mm:ss 输入"
                            dateResult = ""
                            return@WzBtn
                        }
                        dateResult = r.toString()
                        dateMsg = ""
                    })
                }
                Spacer(Modifier.height(8.dp))
                if (dateResult.isNotEmpty()) {
                    Text(
                        "$dateResult ms", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt, fontFamily = Mono,
                        modifier = Modifier.fillMaxWidth().clickable { copyText(dateResult); dateMsg = "转换结果 已复制" }.padding(vertical = 2.dp),
                    )
                    Text("点按即复制", fontSize = 11.5.sp, color = Dim)
                } else {
                    Text("格式：yyyy-MM-dd HH:mm:ss", fontSize = 11.5.sp, color = Dim)
                }
                if (dateMsg.isNotEmpty()) {
                    Text(dateMsg, fontSize = 12.sp, color = if (dateMsg.contains("格式不对")) Warn else Acc, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
