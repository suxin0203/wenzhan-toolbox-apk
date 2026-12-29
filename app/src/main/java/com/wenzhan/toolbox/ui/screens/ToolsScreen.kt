package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ElectricBike
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzChevron
import com.wenzhan.toolbox.ui.components.WzRow
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccSoft

/**
 * 工具页：只有两个分组 —— 「电车工具」(调压) 与「更多」(二维码 / Base64 / 时间戳 / 门锁)。
 */
@Composable
fun ToolsScreen(onOpenMore: () -> Unit, onOpenQr: () -> Unit, onOpenBase64: () -> Unit, onOpenTimestamp: () -> Unit, onOpenNiu: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "工具")
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 96.dp)) {
            WzSecTitle("电车工具")
            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "调压", sub = "小牛车机 · 蓝牙连接 · 48 / 60 / 72V 调压",
                icon = Icons.Outlined.ElectricBike, iconTint = Acc, iconBg = AccSoft,
                onClick = onOpenNiu, end = { WzChevron() },
            )
            Spacer(Modifier.height(14.dp))
            WzSecTitle("更多")
            Spacer(Modifier.height(8.dp))
            WzRow(
                title = "二维码工具", sub = "生成 · 识别 · 图片解析",
                icon = Icons.Outlined.QrCode2,
                onClick = onOpenQr, end = { WzChevron() },
            )
            Spacer(Modifier.height(10.dp))
            WzRow(
                title = "Base64 工具", sub = "编码 / 解码",
                icon = Icons.Outlined.Code,
                onClick = onOpenBase64, end = { WzChevron() },
            )
            Spacer(Modifier.height(10.dp))
            WzRow(
                title = "时间戳工具", sub = "秒 / 毫秒 ↔ 日期",
                icon = Icons.Outlined.Schedule,
                onClick = onOpenTimestamp, end = { WzChevron() },
            )
            Spacer(Modifier.height(10.dp))
            WzRow(
                title = "门锁密码", sub = "离线生成 8 位临时密码",
                icon = Icons.Outlined.Lock,
                onClick = onOpenMore, end = { WzChevron() },
            )
        }
    }
}
