package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.core.update.UpdateManager
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.isDarkTheme

/**
 * v0.8.x 应用内更新的状态面板（设置页卡片与首页弹窗共用一份渲染）。
 * 回调由宿主注入（转发给 UpdateManager）。
 */
@Composable
fun UpdateStateContent(
    state: UpdateManager.State,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onRetryDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    val ink = if (isDarkTheme()) Color(0xFF0C1210) else Color.White
    when (val s = state) {
        is UpdateManager.State.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Acc)
            Spacer(Modifier.width(8.dp))
            Text("正在检查更新…", fontSize = 12.5.sp, color = Mut)
        }

        is UpdateManager.State.UpToDate -> Text("✓ 已是最新版本", fontSize = 12.5.sp, color = Acc)

        is UpdateManager.State.Error -> Column {
            Text(s.message, fontSize = 12.5.sp, color = Warn)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onCheck) { Text("重新检查", fontSize = 12.5.sp, color = Acc) }
        }

        is UpdateManager.State.Available -> Column {
            Text(
                "发现新版本 v${s.versionName} · ${s.sizeText}",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Acc,
            )
            if (s.forceUpdate) {
                Spacer(Modifier.height(4.dp))
                Text("该版本必须更新，请下载后完成安装", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Warn)
            }
            if (s.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                // Release 正文原样展示（GitHub Markdown 纯文本降级）
                Text(s.body, fontSize = 12.sp, color = Mut, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onDownload,
                colors = ButtonDefaults.buttonColors(containerColor = Acc, contentColor = ink),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("下载更新包", fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
        }

        is UpdateManager.State.Downloading -> Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "下载中 ${s.percent}%",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Acc,
                )
                Spacer(Modifier.weight(1f))
                if (s.speedText.isNotEmpty()) Text(s.speedText, fontSize = 11.5.sp, color = Mut)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { s.percent / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = Acc,
                trackColor = CardBg,
            )
            Spacer(Modifier.height(4.dp))
            Row {
                Text(s.progressText, fontSize = 11.5.sp, color = Mut)
                if (s.viaMirror) {
                    Spacer(Modifier.width(6.dp))
                    Text("· 镜像通道", fontSize = 11.5.sp, color = Mut)
                }
            }
            if (s.slow) {
                Spacer(Modifier.height(4.dp))
                Text("网络较慢，可切换网络后重试，或点下方镜像加速", fontSize = 11.5.sp, color = Warn)
            }
        }

        is UpdateManager.State.DownloadFailed -> Column {
            Text("下载失败：${s.message}", fontSize = 12.5.sp, color = Warn)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRetryDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = Acc, contentColor = ink),
                ) {
                    Text(
                        if (s.viaMirror) "重试（直连）" else "镜像加速重试",
                        fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        is UpdateManager.State.InstallReady -> Column {
            Text("✓ 下载完成", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Acc)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onInstall,
                colors = ButtonDefaults.buttonColors(containerColor = Acc, contentColor = ink),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("立即安装", fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(4.dp))
            Text(
                "安装时如提示「未知来源」，请在系统弹窗中允许本应用安装",
                fontSize = 11.5.sp, color = Dim,
            )
        }

        else -> {}
    }
}
