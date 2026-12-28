package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzSecTitle
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.theme.Mut

// 组件固定深色底，不随 App 主题变化（与 widget/ 下 RemoteViews 的颜色保持一致）
private val WgBg = Color(0xFF12161F)
private val WgTxt = Color(0xFFEEF2F7)
private val WgMut = Color(0xFF8B94A6)
private val WgAcc = Color(0xFF35D9B8)
private val WgBad = Color(0xFFF0726D)
private val WgDim = Color(0xFF5C6575)

/**
 * 桌面小组件（原型 scr-widget）：两个 4×2 组件的状态预览与说明。
 * 真正的小组件由 widget/ 下的 RemoteViews 提供，这里按原型做固定深色预览。
 */
@Composable
fun WidgetScreen(onBack: () -> Unit) {
    var smartState by remember { mutableIntStateOf(0) } // 0 充电中 1 静置 2 刷新失败 3 初始
    var bleState by remember { mutableIntStateOf(0) }   // 0 正常 1 无数据

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(title = "桌面小组件", subtitle = "4×2 · 固定深色底 · 不随主题", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            WzSecTitle("智霸组件 · 智霸锂电电量", trailing = "4×2")
            Spacer(Modifier.height(8.dp))
            WzSegs(
                items = listOf("充电中", "静置", "刷新失败", "初始"), selected = smartState,
                onSelect = { smartState = it }, modifier = Modifier.fillMaxWidth(), small = true,
            )
            Spacer(Modifier.height(10.dp))
            // 预览台
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF141C26)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (smartState) {
                    0 -> {
                        WgSmart(big = "79", bigColor = WgAcc, rightTop = "充电中", rightTopColor = WgAcc, rightMain = "336 W", rightSub = "4.2 A",
                            sub = listOf("28°C", "压差 12mV", "80V"))
                        WgSmart(compact = true, big = "79", bigColor = WgAcc, rightTop = "充电中", rightTopColor = WgAcc, rightMain = "336 W", rightSub = "4.2 A",
                            sub = listOf("28°C", "压差 12mV", "80V"))
                        Text("宽版 / 紧凑版", fontSize = 11.5.sp, color = Color(0xFF475467))
                    }
                    1 -> WgSmart(big = "79", bigColor = WgAcc, rightTop = "静置中", rightTopColor = WgMut,
                        sub = listOf("28°C", "压差 12mV", "80V"))
                    2 -> WgSmart(big = "--", bigColor = WgBad, rightTop = "刷新失败", rightTopColor = WgBad, sub = listOf("刷新失败 · 打开 APP 查看"))
                    else -> WgSmart(big = "--", bigColor = WgMut, sub = listOf("智霸锂电 · 打开 APP 刷新"))
                }
            }

            Spacer(Modifier.height(14.dp))
            WzSecTitle("蓝牙组件 · 智霸蓝牙电量", trailing = "4×2")
            Spacer(Modifier.height(8.dp))
            WzSegs(
                items = listOf("正常", "无数据"), selected = bleState,
                onSelect = { bleState = it }, modifier = Modifier.fillMaxWidth(), small = true,
            )
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF141C26)).padding(16.dp),
            ) {
                if (bleState == 0) {
                    WgBle(big = "62", bigColor = WgAcc, rightMain = "蓝牙电显", sub = listOf("HBB **** 7K2", "扫描于 12:04"))
                } else {
                    WgBle(big = "--", bigColor = WgMut, rightMain = "蓝牙电显", sub = listOf("点右上角扫描"))
                }
            }

            Spacer(Modifier.height(14.dp))
            WzCard(flat = true, tight = true) {
                Text("点击打开 App · 右上角刷新 · 固定深色底", fontSize = 11.5.sp, lineHeight = 18.sp, color = Mut)
                Text("添加方式：桌面空白处长按 → 小组件 → 文栈工具箱", fontSize = 11.5.sp, lineHeight = 18.sp, color = Mut, modifier = Modifier.padding(top = 6.dp))
                Text("蓝牙组件自动刷新间隔在「电池 → 蓝牙电池 → 高级与诊断」里设置。", fontSize = 11.5.sp, lineHeight = 18.sp, color = WgAcc, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** 智霸锂电组件预览（宽版 / 紧凑版） */
@Composable
private fun WgSmart(
    big: String,
    bigColor: Color,
    compact: Boolean = false,
    rightTop: String? = null,
    rightTopColor: Color = WgAcc,
    rightMain: String? = null,
    rightSub: String? = null,
    sub: List<String> = emptyList(),
    tail: String? = null,
) {
    val m = if (compact) Modifier.widthIn(max = 250.dp) else Modifier
    Column(
        m.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WgBg).padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("智霸锂电", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = WgMut)
            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x14FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Refresh, null, tint = WgAcc, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(big, fontSize = if (compact) 34.sp else 46.sp, lineHeight = if (compact) 36.sp else 48.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = bigColor)
                if (big != "--") Text("%", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = bigColor.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 4.dp))
            }
            if (rightTop != null || rightMain != null) {
                Column(horizontalAlignment = Alignment.End) {
                    if (rightTop != null) Text(rightTop, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = rightTopColor)
                    if (rightMain != null) Text(rightMain, fontSize = if (compact) 17.sp else 22.sp, lineHeight = 24.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = WgTxt)
                    if (rightSub != null) Text(rightSub, fontSize = if (compact) 11.sp else 13.sp, lineHeight = 15.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = WgTxt)
                }
            }
        }
        if (sub.isNotEmpty() || tail != null) {
            Spacer(Modifier.height(7.dp))
            val parts = sub + listOfNotNull(tail)
            Row {
                parts.forEachIndexed { i, s ->
                    if (i > 0) Text(" · ", fontSize = 11.5.sp, color = WgDim)
                    Text(s, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = WgTxt)
                }
            }
        }
    }
}

/** 智霸蓝牙电量组件预览 */
@Composable
private fun WgBle(big: String, bigColor: Color, rightMain: String, sub: List<String>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WgBg).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("智霸蓝牙电量", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = WgMut)
            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x14FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Refresh, null, tint = WgAcc, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(big, fontSize = 46.sp, lineHeight = 48.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = bigColor)
                if (big != "--") Text("%", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = bigColor.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(rightMain, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = WgMut, modifier = Modifier.padding(bottom = 6.dp))
        }
        Spacer(Modifier.height(7.dp))
        Row {
            sub.forEachIndexed { i, s ->
                if (i > 0) Text(" · ", fontSize = 11.5.sp, color = WgDim)
                Text(s, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = WgTxt)
            }
        }
    }
}
