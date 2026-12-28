package com.wenzhan.toolbox.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.wenzhan.toolbox.core.battery.BatteryFormat

/**
 * 电芯温度统一分色（首页 / 详情 / 控制 / 充电卡 / 小组件一致）：
 * <12°C 低温蓝 · 12–44°C 适宜绿 · 45–59°C 偏高黄 · ≥60°C 过高红。
 */
@Composable
fun tempColorFor(tempC: Double?): Color = when (BatteryFormat.tempLevel(tempC)) {
    BatteryFormat.TempLevel.COLD -> Cold
    BatteryFormat.TempLevel.OK -> Acc
    BatteryFormat.TempLevel.WARN -> Warn
    BatteryFormat.TempLevel.BAD -> Bad
    BatteryFormat.TempLevel.UNKNOWN -> Txt
}
