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
 * 全局语义色：深浅两套。全局仅 Acc 一个强调色（电量/开关/进度/主操作）。
 * 页面统一引用这些常量（名字与旧版一致，业务代码零改动）。
 */
val Bg: Color @Composable get() = if (isDarkTheme()) Color(0xFF0B0E14) else Color(0xFFF7F8FA)
val CardBg: Color @Composable get() = if (isDarkTheme()) Color(0xFF12161F) else Color(0xFFFFFFFF)
val CardBg2: Color @Composable get() = if (isDarkTheme()) Color(0xFF171C27) else Color(0xFFF0F2F5)
val Line: Color @Composable get() = if (isDarkTheme()) Color(0x14FFFFFF) else Color(0xFFE2E5EA)
val Txt: Color @Composable get() = if (isDarkTheme()) Color(0xFFEEF2F7) else Color(0xFF1A1D24)
val Mut: Color @Composable get() = if (isDarkTheme()) Color(0xFF8B94A6) else Color(0xFF5C6575)
val Dim: Color @Composable get() = if (isDarkTheme()) Color(0xFF5C6575) else Color(0xFF9AA1AD)
val Acc: Color @Composable get() = if (isDarkTheme()) Color(0xFF35D9B8) else Color(0xFF0E8F7A)
val AccDeep: Color @Composable get() = if (isDarkTheme()) Color(0xFF0E8F7A) else Color(0xFF0A6B5B)
val Warn: Color @Composable get() = if (isDarkTheme()) Color(0xFFF0B04D) else Color(0xFFB26A00)
val Bad: Color @Composable get() = if (isDarkTheme()) Color(0xFFF0726D) else Color(0xFFC0392F)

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
