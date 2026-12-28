package com.wenzhan.toolbox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * 主题模式全局状态：设置页写入（同时持久化到 AppStore），ToolboxTheme/语义色读取。
 * system=跟随系统（默认） light=浅色 dark=深色。
 */
object AppTheme {
    var mode by mutableStateOf("system")
}

/** 当前是否深色：优先用户选择，system 时跟随系统。 */
@Composable
fun isDarkTheme(): Boolean = when (AppTheme.mode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

/**
 * 全局语义色：深浅两套，取值与《重构原型》app.css 的 token 一一对应。
 * 页面统一引用这些常量（旧名字保留，业务代码零改动）。
 */
val Bg: Color @Composable get() = if (isDarkTheme()) Color(0xFF0B0E14) else Color(0xFFF4F6F9)
val CardBg: Color @Composable get() = if (isDarkTheme()) Color(0xFF12161F) else Color(0xFFFFFFFF)
val CardBg2: Color @Composable get() = if (isDarkTheme()) Color(0xFF171C27) else Color(0xFFEDF1F6)
val Surface2: Color @Composable get() = CardBg2
val Surface3: Color @Composable get() = if (isDarkTheme()) Color(0xFF232B3A) else Color(0xFFDDE4EE)
val Line: Color @Composable get() = if (isDarkTheme()) Color(0x12FFFFFF) else Color(0x12101828)
val Line2: Color @Composable get() = if (isDarkTheme()) Color(0x24FFFFFF) else Color(0x24101828)
val Txt: Color @Composable get() = if (isDarkTheme()) Color(0xFFEEF2F7) else Color(0xFF111827)
val Mut: Color @Composable get() = if (isDarkTheme()) Color(0xFF8B94A6) else Color(0xFF5F6B7D)
val Dim: Color @Composable get() = if (isDarkTheme()) Color(0xFF7C8698) else Color(0xFF6E7787)
val Acc: Color @Composable get() = if (isDarkTheme()) Color(0xFF35D9B8) else Color(0xFF0B7A68)
val AccDeep: Color @Composable get() = if (isDarkTheme()) Color(0xFF0E8F7A) else Color(0xFF0A6B5B)
val AccInk: Color @Composable get() = if (isDarkTheme()) Color(0xFF06231D) else Color(0xFFFFFFFF)
val AccSoft: Color @Composable get() = if (isDarkTheme()) Color(0x1F35D9B8) else Color(0x1A0E8F7A)
val Warn: Color @Composable get() = if (isDarkTheme()) Color(0xFFF0B04D) else Color(0xFFB26A00)
val WarnSoft: Color @Composable get() = if (isDarkTheme()) Color(0x24F0B04D) else Color(0x1FB26A00)
val Bad: Color @Composable get() = if (isDarkTheme()) Color(0xFFF0726D) else Color(0xFFC0392F)
val BadSoft: Color @Composable get() = if (isDarkTheme()) Color(0x24F0726D) else Color(0x1AC0392F)
/** 低温（<12°C）：蓝色。大电流充电/骑行前需回温 */
val Cold: Color @Composable get() = if (isDarkTheme()) Color(0xFF5AB0FF) else Color(0xFF1D6FD6)
val ColdSoft: Color @Composable get() = if (isDarkTheme()) Color(0x245AB0FF) else Color(0x1F1D6FD6)
val Num: Color @Composable get() = if (isDarkTheme()) Color(0xFFF5C34D) else Color(0xFFA86E00)

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    val dark = isDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) {
            darkColorScheme(
                primary = Acc,
                background = Bg,
                surface = CardBg,
                surfaceVariant = CardBg2,
                onPrimary = Color(0xFF06231D),
                onBackground = Txt,
                onSurface = Txt,
                outline = Line,
            )
        } else {
            lightColorScheme(
                primary = Acc,
                background = Bg,
                surface = CardBg,
                surfaceVariant = CardBg2,
                onPrimary = Color(0xFFFFFFFF),
                onBackground = Txt,
                onSurface = Txt,
                outline = Line,
            )
        },
        content = content,
    )
}
