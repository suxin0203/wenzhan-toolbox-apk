package com.wenzhan.toolbox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt

/**
 * v0.8.2 问号说明点：把原来铺在页面里的解释性长文案收进「?」，点一下才展开（DropdownMenu 悬浮，不撑布局）。
 * 不传 text 时不渲染，方便按条件挂说明。
 */
@Composable
fun InfoDot(text: String?, size: Int = 16) {
    if (text.isNullOrBlank()) return
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "?",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (open) Acc else Mut,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .size(size.dp)
                .background(if (open) Acc.copy(alpha = 0.15f) else Line, CircleShape)
                .clickable { open = !open }
                .wrapContentSize(Alignment.Center),
        )
        // DropdownMenu 官方时序稳定：点外部自动关闭，不撑开页面布局
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(272.dp),
        ) {
            Text(
                text,
                color = Txt,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}
