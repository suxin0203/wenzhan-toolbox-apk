package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt

/**
 * v0.8.2 桌面小组件说明页：两个 4×2 组件（智霸锂电电量 / 智霸蓝牙电量）各自的状态与添加方式。
 * 真正的小组件由 widget/ 下的 RemoteViews 提供，这里只做说明与状态一览。
 */
@Composable
fun WidgetScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("桌面小组件", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Txt)
        }
        Spacer(Modifier.height(6.dp))

        OutlinedCard(
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("智霸锂电电量", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt)
                Text("充电中 · 79% + 336 W，下一行 4.2A · 80V · 28°C · 压差 12mV", fontSize = 12.5.sp, color = Mut)
                Text("静置 · 电量 + 温度 + 压差；刷新失败 / 初始态显示 --%", fontSize = 12.5.sp, color = Mut)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedCard(
            colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("智霸蓝牙电量", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt)
                Text("62% + 掩码编号 + 扫描于 12:04", fontSize = 12.5.sp, color = Mut)
                Text("无数据 · --% +「蓝牙电显 · 点右上角扫描」", fontSize = 12.5.sp, color = Mut)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("添加方式：桌面空白处长按 → 小组件 → 文栈工具箱", fontSize = 12.5.sp, color = Mut)
        Spacer(Modifier.height(4.dp))
        Text("点击整卡打开 APP，右上角按钮立即刷新；组件固定深色底，不随 APP 主题变化。", fontSize = 12.5.sp, color = Mut)
        Spacer(Modifier.height(10.dp))
        Text("蓝牙组件自动刷新间隔在「电池 → 蓝牙电池 → 高级与诊断」里设置。", fontSize = 12.5.sp, color = Acc)
    }
}
