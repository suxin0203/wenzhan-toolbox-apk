package com.wenzhan.toolbox.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.QrCode2
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut

/** 谷歌风格按压反馈：spring 缩放 + Material 涟漪。 */
private fun Modifier.pressClick(scaleDown: Float = 0.96f, onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "pressScale",
    )
    this
        .scale(scale)
        .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
}

/**
 * 工具页（定位：电动车服务）。v0.7.1 二轮反馈：卡片网格改**一行一行列表**，
 * 小牛调压 / 二维码工具 / 更多工具各占一行，统一样式（图标+标题+描述+右箭头）。
 */
@Composable
fun ToolsScreen(onOpenMore: () -> Unit, onOpenQr: () -> Unit, onOpenNiu: () -> Unit, onOpenBase64: () -> Unit, onOpenTimestamp: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 96.dp)) {
        Text("工具", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
        Spacer(Modifier.height(14.dp))
        ToolRow(Icons.Filled.Bolt, "小牛调压", "蓝牙连车机 · 48 / 60 / 72V 切换", accent = true, onClick = onOpenNiu)
        Spacer(Modifier.height(10.dp))
        ToolRow(Icons.Outlined.QrCode2, "二维码工具", "文本生成 · 扫码识别 · 图片解析", onClick = onOpenQr)
        Spacer(Modifier.height(10.dp))
        // v0.8.0 新增:Base64 编解码 + 时间戳转换
        ToolRow(Icons.Outlined.Code, "Base64 工具", "文本编码 · 解码 · 一键复制", onClick = onOpenBase64)
        Spacer(Modifier.height(10.dp))
        ToolRow(Icons.Outlined.Schedule, "时间戳工具", "时间戳 ↔ 日期互转 · 实时当前值", onClick = onOpenTimestamp)
        Spacer(Modifier.height(10.dp))
        ToolRow(Icons.Outlined.Apps, "更多工具", "门锁临时密码 · 内测中 · 更多功能入口", onClick = onOpenMore)
    }
}

/** 列表行：整行卡，左图标 + 标题/描述 + 右箭头；accent=true 时主题色描边突出高频入口。 */
@Composable
private fun ToolRow(
    icon: ImageVector,
    title: String,
    desc: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedCard(
        Modifier.fillMaxWidth().pressClick(onClick = onClick),
        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (accent) Acc.copy(alpha = 0.55f) else Line),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, null, tint = Acc, modifier = Modifier.size(if (accent) 28.dp else 24.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = if (accent) 16.sp else 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                Spacer(Modifier.height(3.dp))
                Text(desc, fontSize = 12.5.sp, color = Mut)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Dim,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
