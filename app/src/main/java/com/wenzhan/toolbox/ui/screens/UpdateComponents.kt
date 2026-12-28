package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.update.UpdateManager
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Surface2
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn

/**
 * 应用内更新的状态面板（检查更新抽屉 / 首页升级弹窗共用一份渲染），对齐原型 scr-mine 的 6 种更新状态。
 */
@Composable
fun UpdateStateContent(
    state: UpdateManager.State,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onRetryDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit = {},
    /** 弹窗自带标题时不需要卡内再重复版本号 */
    showTitle: Boolean = true,
) {
    when (val s = state) {
        is UpdateManager.State.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Acc)
            Spacer(Modifier.width(8.dp))
            Text("正在检查更新…", fontSize = 12.5.sp, color = Mut)
        }

        is UpdateManager.State.UpToDate -> WzBtn("检查更新", onClick = onCheck, block = true)

        is UpdateManager.State.Error -> Column {
            WzCard(flat = true, tight = true) {
                Text("检查失败：${s.message}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Bad)
                Text("可稍后重试，或切换网络后再试。", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            WzBtn("重新检查", onClick = onCheck, block = true)
        }

        is UpdateManager.State.Available -> Column {
            WzCard(tight = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showTitle) {
                        Text(
                            "新版本 v${s.versionName} · ${s.sizeText}",
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f),
                        )
                    } else {
                        // 弹窗标题已带版本号：这里仍保留包体大小，避免信息丢失
                        Text("更新包 ${s.sizeText}", fontSize = 12.sp, color = Mut, modifier = Modifier.weight(1f))
                    }
                    if (s.forceUpdate) WzPill("强制更新", tone = WzTone.Bad)
                }
                if (s.body.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    // Release 正文可滚动，再长也不挤压按钮
                    Box(Modifier.fillMaxWidth().heightIn(max = 168.dp).verticalScroll(rememberScrollState())) {
                        Text(s.body, fontSize = 11.5.sp, color = Mut, lineHeight = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // 强制更新（minor 版本升级）不可稍后关闭，不提供“稍后”按钮
                if (!s.forceUpdate) {
                    WzBtn("稍后", onClick = onDismiss, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                }
                WzBtn("下载更新包", onClick = onDownload, modifier = Modifier.weight(if (s.forceUpdate) 1f else 2f))
            }
        }

        is UpdateManager.State.Downloading -> Column {
            WzCard(tight = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("正在下载 · ${s.percent}%", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
                    if (s.viaMirror) WzPill("镜像通道")
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Surface2)) {
                    Box(Modifier.fillMaxWidth(s.percent.coerceIn(0, 100) / 100f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Acc))
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    listOf(s.progressText, s.speedText).filter { it.isNotBlank() }.joinToString(" · "),
                    fontSize = 11.5.sp, color = Mut,
                )
                Text("下载在系统通知栏可见；超过 10 秒且进度 < 3% 会提示切换网络或镜像加速。", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 5.dp))
                if (s.slow) {
                    Text("网络较慢，可切换网络后重试，或点下方镜像加速", fontSize = 11.5.sp, color = Warn, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }

        is UpdateManager.State.DownloadFailed -> Column {
            WzCard(tight = true) {
                Text("下载失败：${s.message}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Bad)
                Text("可切换镜像通道重试，或切换网络后再试。", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            WzBtn(if (s.viaMirror) "重试（直连）" else "镜像加速重试", onClick = onRetryDownload, block = true)
        }

        is UpdateManager.State.InstallReady -> Column {
            WzCard(tight = true) {
                Text("下载完成", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                Text("安装时如提示「未知来源」，请在系统弹窗中允许本应用安装。", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            WzBtn("立即安装", onClick = onInstall, block = true)
        }

        else -> {}
    }
}
