package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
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
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut

@Composable
fun ToolsScreen(onOpenLock: () -> Unit, onOpenQr: () -> Unit, onOpenNiu: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
                Modifier.weight(1f).height(128.dp).clickable { onOpenLock() },
                colors = CardDefaults.cardColors(containerColor = CardBg),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("▣", fontSize = 22.sp, color = Color(0xFF7A8CFF))
                    Spacer(Modifier.height(6.dp))
                    Text("门锁临时密码", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${AppStore.lockName} · 下一序号 ${AppStore.nextIndex}\n离线可用",
                        fontSize = 11.sp,
                        color = Mut,
                        lineHeight = 16.sp,
                    )
                }
            }
            Card(
                Modifier.weight(1f).height(128.dp).clickable { onOpenQr() },
                colors = CardDefaults.cardColors(containerColor = CardBg),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0x3335D9B8)),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("▤", fontSize = 22.sp, color = Acc)
                    Spacer(Modifier.height(6.dp))
                    Text("二维码工具", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text("文本生成 / 扫码识别\n图片解析", fontSize = 11.sp, color = Mut, lineHeight = 16.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
                Modifier.weight(1f).height(128.dp).clickable { onOpenNiu() },
                colors = CardDefaults.cardColors(containerColor = CardBg),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0x33F0B04D)),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("⚡", fontSize = 22.sp, color = Color(0xFFF0B04D))
                    Spacer(Modifier.height(6.dp))
                    Text("小牛调压", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "蓝牙连车机\n48 / 60 / 72V 切换",
                        fontSize = 11.sp,
                        color = Mut,
                        lineHeight = 16.sp,
                    )
                }
            }
            Card(
                Modifier.weight(1f).height(128.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("＋", fontSize = 22.sp, color = Dim)
                    Spacer(Modifier.height(6.dp))
                    Text("后续小工具预留位", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Dim)
                    Spacer(Modifier.height(4.dp))
                    Text("敬请期待", fontSize = 11.sp, color = Dim)
                }
            }
        }
    }
}
