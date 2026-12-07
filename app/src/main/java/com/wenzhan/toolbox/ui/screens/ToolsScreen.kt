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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Tune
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
 * 工具页（定位：电动车服务）：
 * ① 小牛调压 ② 二维码工具 ③ 更多工具（门锁密码等低频入口，整行卡）。
 * 蓝牙电显与设置均为底部一级菜单。
 */
@Composable
fun ToolsScreen(onOpenMore: () -> Unit, onOpenQr: () -> Unit, onOpenNiu: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 96.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // v0.7.1 用户反馈:小牛调压高频使用,卡片放大为横向两格(2/3 宽)+主题色描边强化
            OutlinedCard(
                // v0.7.1 字号增大后 128dp 装不下三行描述,统一 140dp
                Modifier.weight(2f).height(140.dp).pressClick { onOpenNiu() },
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Acc.copy(alpha = 0.55f)),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Icon(Icons.Filled.Bolt, null, tint = Acc, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("小牛调压", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "蓝牙连车机\n48 / 60 / 72V 切换",
                        fontSize = 12.5.sp,
                        color = Mut,
                        lineHeight = 18.sp,
                    )
                }
            }
            OutlinedCard(
                Modifier.weight(1f).height(140.dp).pressClick { onOpenQr() },
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Line),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Icon(Icons.Outlined.QrCode2, null, tint = Acc, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("二维码工具", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text("文本生成 / 扫码识别\n图片解析", fontSize = 12.5.sp, color = Mut, lineHeight = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // 更多工具:整行卡(设置已回归底栏一级菜单)
        OutlinedCard(
            Modifier.fillMaxWidth().height(96.dp).pressClick { onOpenMore() },
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Line),
        ) {
            Row(
                Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Apps, null, tint = Acc, modifier = Modifier.size(24.dp))
                Column {
                    Text("更多工具", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text("门锁临时密码 · 内测中 · 更多功能入口", fontSize = 12.5.sp, color = Mut)
                }
            }
        }
    }
}
