package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn

/** 更多工具：低频/内测功能的统一入口（当前：门锁临时密码）。 */
@Composable
fun ToolsMoreScreen(onBack: () -> Unit, onOpenLock: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Txt)
            }
            Text("更多工具", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(14.dp))

        OutlinedCard(
            Modifier.fillMaxWidth().clickable { onOpenLock() },
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("门锁临时密码", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "内测中",
                            fontSize = 9.sp,
                            color = Warn,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(Warn.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("离线生成 8 位临时密码 · 个人自用", fontSize = 12.5.sp, color = Mut)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Mut)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 4.dp, vertical = 10.dp), color = Line)
        Text("更多工具持续收集中", fontSize = 12.5.sp, color = Dim)
        Spacer(Modifier.height(20.dp))
    }
}
