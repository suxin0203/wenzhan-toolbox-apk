package com.wenzhan.toolbox.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.foundation.layout.width
import com.wenzhan.toolbox.ui.theme.Warn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.CardBg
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

@Composable
fun ToolsScreen(onOpenLock: () -> Unit, onOpenQr: () -> Unit, onOpenNiu: () -> Unit, onOpenBleBattery: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedCard(
                Modifier.weight(1f).height(128.dp).pressClick { onOpenNiu() },
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Line),
            ) {
                Column(Modifier.padding(14.dp)) {
                    androidx.compose.material3.Icon(Icons.Outlined.Bolt, null, tint = Acc, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("小牛调压", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "蓝牙连车机\n48 / 60 / 72V 切换",
                        fontSize = 11.sp,
                        color = Mut,
                        lineHeight = 16.sp,
                    )
                }
            }
            OutlinedCard(
                Modifier.weight(1f).height(128.dp).pressClick { onOpenQr() },
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Line),
            ) {
                Column(Modifier.padding(14.dp)) {
                    androidx.compose.material3.Icon(Icons.Outlined.QrCode2, null, tint = Acc, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("二维码工具", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text("文本生成 / 扫码识别\n图片解析", fontSize = 11.sp, color = Mut, lineHeight = 16.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedCard(
                Modifier.weight(1f).height(128.dp).pressClick { onOpenLock() },
                colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    androidx.compose.material3.Icon(Icons.Outlined.Lock, null, tint = Acc, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("门锁临时密码", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${AppStore.lockName} · 下一序号 ${AppStore.nextIndex}\n离线可用",
                        fontSize = 11.sp,
                        color = Mut,
                        lineHeight = 16.sp,
                    )
                }
            }
            OutlinedCard(
                Modifier.weight(1f).height(128.dp).pressClick { onOpenBleBattery() },
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Line),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(Icons.Outlined.Bluetooth, null, tint = Acc, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("内测", fontSize = 9.sp, color = Warn, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("蓝牙电显", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "智霸电池广播读电\n无需连接 · 内测",
                        fontSize = 11.sp,
                        color = Mut,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}
