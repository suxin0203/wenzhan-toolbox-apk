package com.wenzhan.toolbox.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0B0E14)
val CardBg = Color(0xFF12161F)
val CardBg2 = Color(0xFF171C27)
val Line = Color(0x14FFFFFF)
val Txt = Color(0xFFEEF2F7)
val Mut = Color(0xFF8B94A6)
val Dim = Color(0xFF5C6575)
val Acc = Color(0xFF35D9B8)
val AccDeep = Color(0xFF0E8F7A)
val Warn = Color(0xFFF0B04D)
val Bad = Color(0xFFF0726D)

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Acc,
            background = Bg,
            surface = CardBg,
            surfaceVariant = CardBg2,
            onPrimary = Color(0xFF06231D),
            onBackground = Txt,
            onSurface = Txt,
            outline = Line,
        ),
        content = content,
    )
}
