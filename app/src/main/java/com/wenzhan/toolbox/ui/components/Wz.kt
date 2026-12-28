package com.wenzhan.toolbox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccInk
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.BadSoft
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Line2
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Surface2
import com.wenzhan.toolbox.ui.theme.Surface3
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Warn
import com.wenzhan.toolbox.ui.theme.WarnSoft

/** 等宽数字字体（原型 .mono）：电量、电压、电流等数值统一用它 */
val Mono = FontFamily.Monospace

/** 卡片阴影：对齐原型 box-shadow 0 8px 22px */
private val CardShape = RoundedCornerShape(20.dp)
private val RowShape = RoundedCornerShape(16.dp)

/** 圆角卡片：默认 20dp 圆角 + 阴影 + 14dp 内边距；tight=16dp/11×13；flat=surface2 无阴影 */
@Composable
fun WzCard(
    modifier: Modifier = Modifier,
    flat: Boolean = false,
    tight: Boolean = false,
    padding: Dp? = null,
    radius: Dp = if (tight) 16.dp else 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    val p = padding ?: if (tight) 12.dp else 14.dp
    Column(
        modifier
            .fillMaxWidth()
            .then(if (flat) Modifier else Modifier.shadow(8.dp, shape))
            .clip(shape)
            .background(if (flat) Surface2 else CardBg)
            .padding(p),
        content = content,
    )
}

/** 列表行：图标块 + 标题/副标题 + 尾部；可点击 */
@Composable
fun WzRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Txt,
    iconBg: Color = Surface2,
    titleBadge: (@Composable () -> Unit)? = null,
    sub: String? = null,
    onClick: (() -> Unit)? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val base = modifier
        .fillMaxWidth()
        .shadow(8.dp, RowShape)
        .clip(RowShape)
        .background(CardBg)
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        .padding(horizontal = 14.dp, vertical = 12.dp)
    Row(base, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(
                Modifier.size(38.dp).background(iconBg, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = iconTint, modifier = Modifier.size(19.dp)) }
            Spacer(Modifier.width(11.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Txt,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (titleBadge != null) { Spacer(Modifier.width(5.dp)); titleBadge() }
            }
            if (!sub.isNullOrBlank()) {
                Text(
                    sub, fontSize = 11.5.sp, color = Mut, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (end != null) {
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = end)
        }
    }
}

/** 行尾箭头 */
@Composable
fun WzChevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Mut, modifier = Modifier.size(18.dp))
}

/** 分组小标题（12sp 粗体 mut） */
@Composable
fun WzSecTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null, trailingContent: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Mut, letterSpacing = 0.4.sp)
        if (trailingContent != null) trailingContent()
        else if (trailing != null) Text(trailing, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Dim)
    }
}

enum class WzTone { Acc, Warn, Bad, Mute, Line }

@Composable
fun WzPill(text: String, modifier: Modifier = Modifier, tone: WzTone = WzTone.Acc) {
    val bg = when (tone) {
        WzTone.Acc -> AccSoft; WzTone.Warn -> WarnSoft; WzTone.Bad -> BadSoft
        WzTone.Mute -> Surface2; WzTone.Line -> Color.Transparent
    }
    val fg = when (tone) {
        WzTone.Acc -> Acc; WzTone.Warn -> Warn; WzTone.Bad -> Bad
        WzTone.Mute -> Mut; WzTone.Line -> Mut
    }
    Box(
        modifier
            .height(26.dp)
            .then(if (tone == WzTone.Line) Modifier.border(1.dp, Line2, CircleShape) else Modifier)
            .background(bg, CircleShape)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1) }
}

@Composable
fun WzBadge(text: String, modifier: Modifier = Modifier, tone: WzTone = WzTone.Acc) {
    val bg = when (tone) {
        WzTone.Acc -> AccSoft; WzTone.Warn -> WarnSoft; WzTone.Bad -> BadSoft
        WzTone.Mute -> Surface2; WzTone.Line -> Color.Transparent
    }
    val fg = when (tone) {
        WzTone.Acc -> Acc; WzTone.Warn -> Warn; WzTone.Bad -> Bad
        WzTone.Mute -> Mut; WzTone.Line -> Mut
    }
    Box(
        modifier
            .height(19.dp)
            .then(if (tone == WzTone.Line) Modifier.border(1.dp, Line2, RoundedCornerShape(5.dp)) else Modifier)
            .background(bg, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1) }
}

enum class WzBtnKind { Primary, Line, Ghost, Mute, Danger }

/** 胶囊按钮：block=整行 48 高；small=32 高 */
@Composable
fun WzBtn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: WzBtnKind = WzBtnKind.Primary,
    small: Boolean = false,
    block: Boolean = false,
    enabled: Boolean = true,
) {
    val h = when { block -> 48.dp; small -> 32.dp; else -> 40.dp }
    val bg = if (!enabled) Surface2 else when (kind) {
        WzBtnKind.Primary -> Acc
        WzBtnKind.Line -> Surface2
        WzBtnKind.Ghost -> Color.Transparent
        WzBtnKind.Mute -> Surface2
        WzBtnKind.Danger -> Bad
    }
    val fg = if (!enabled) Dim else when (kind) {
        WzBtnKind.Primary -> AccInk
        WzBtnKind.Line -> Txt
        WzBtnKind.Ghost -> Txt
        WzBtnKind.Mute -> Dim
        WzBtnKind.Danger -> if (isDark()) Color(0xFF2A0908) else Color.White
    }
    val shape = CircleShape
    Box(
        modifier
            .then(if (block) Modifier.fillMaxWidth() else Modifier)
            .height(h)
            .then(if ((kind == WzBtnKind.Ghost && enabled) || (kind == WzBtnKind.Line && enabled)) Modifier.border(1.dp, Line2, shape) else Modifier)
            .background(bg, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = if (small) 12.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = if (block) 15.sp else if (small) 12.5.sp else 13.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}

@Composable
private fun isDark(): Boolean = com.wenzhan.toolbox.ui.theme.isDarkTheme()

/** 分段控件（segs）：默认选中态=白/深面片带阴影；accent=true 时选中态=强调色 */
@Composable
fun WzSegs(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    accent: Boolean = false,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(if (small) 12.dp else 15.dp))
            .background(Surface2)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, label ->
            val on = i == selected
            val shape = RoundedCornerShape(if (small) 10.dp else 11.dp)
            Box(
                Modifier
                    .weight(1f)
                    .height(if (small) 30.dp else 34.dp)
                    .then(if (on && !accent) Modifier.shadow(2.dp, shape) else Modifier)
                    .clip(shape)
                    .background(if (on) (if (accent) Acc else CardBg) else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = if (small) 12.sp else 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (on) (if (accent) AccInk else Txt) else Mut,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 44×26 开关（原型 .sw）：轨道 Surface3 / Acc，白色 20dp 圆钮 */
@Composable
fun WzSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(44.dp, 26.dp)
            .clip(CircleShape)
            .background(if (checked) Acc else Surface3)
            .clickable { onChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = if (checked) 21.dp else 3.dp)
                .size(20.dp)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

/** 输入框（原型 .field）：44 高、圆角 14、surface2 底；多行时传 minHeight */
@Composable
fun WzField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    unit: String? = null,
    singleLine: Boolean = true,
    mono: Boolean = false,
    textSize: TextUnit = 14.sp,
    minHeight: Dp = 44.dp,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(horizontal = 14.dp, vertical = if (singleLine) 0.dp else 10.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        Box(Modifier.weight(1f), contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, fontSize = textSize, color = Dim, maxLines = if (singleLine) 1 else 3, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                textStyle = TextStyle(
                    color = Txt,
                    fontSize = textSize,
                    fontFamily = if (mono) Mono else FontFamily.Default,
                    lineHeight = textSize * 1.45f,
                ),
                cursorBrush = SolidColor(Acc),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (unit != null) {
            Spacer(Modifier.width(8.dp))
            Text(unit, fontSize = 12.sp, color = Mut, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** 键值行（原型 .kv）：左标签右值，底部分隔线 */
@Composable
fun WzKV(label: String, value: String, modifier: Modifier = Modifier, mono: Boolean = false, valueColor: Color = Txt) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 12.5.sp, color = Mut)
        Spacer(Modifier.width(10.dp))
        Text(
            value, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = valueColor,
            fontFamily = if (mono) Mono else FontFamily.Default, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun WzDivider(modifier: Modifier = Modifier, color: Color = Line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** 输入框上方的小标签 */
@Composable
fun WzLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Mut, letterSpacing = 0.3.sp, modifier = modifier.padding(start = 2.dp, bottom = 6.dp))
}

/** 顶栏：可选返回按钮 + 标题/副标题 + 右侧动作 */
@Composable
fun WzAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = if (onBack != null) 14.dp else 16.dp, end = 14.dp, top = 8.dp, bottom = 6.dp).heightIn(min = 46.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            WzIconBtn(Icons.Filled.KeyboardArrowLeft, onBack, contentDescription = "返回")
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Txt, letterSpacing = 0.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Mut, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (actions != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
    }
}

/** 34dp 圆角图标按钮（原型 .ab-btn） */
@Composable
fun WzIconBtn(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    bg: Color = CardBg,
    tint: Color = Txt,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .size(34.dp)
            .then(if (bg == Color.Transparent) Modifier else Modifier.shadow(8.dp, shape))
            .clip(shape)
            .background(bg)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(19.dp)) }
}

/** 黄色警示条（原型 .warnbox） */
@Composable
fun WzWarnBox(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WarnSoft).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.WarningAmber, null, tint = Warn, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Warn)
    }
}

/** 文字链（原型 .linkbtn） */
@Composable
fun WzLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Acc, fontSize: TextUnit = 12.sp) {
    Text(text, fontSize = fontSize, fontWeight = FontWeight.Bold, color = color, modifier = modifier.clickable { onClick() })
}

/** 底部抽屉（原型 .sheet）：顶部圆角 28、把手、标题 + 关闭 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WzSheet(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(38.dp, 4.dp).background(Line2, CircleShape))
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Txt, modifier = Modifier.weight(1f))
                WzIconBtn(Icons.Filled.Close, onDismiss, bg = Color.Transparent, tint = Mut, contentDescription = "关闭")
            }
            content()
        }
    }
}

/** 对话框（原型 .dialog）：圆角 22，底部两枚胶囊按钮 */
@Composable
fun WzDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String = "确定",
    onConfirm: () -> Unit,
    dismissText: String? = "取消",
    body: String? = null,
    confirmEnabled: Boolean = true,
    // 点外部/返回键时的回调（默认与 onDismiss 相同）；可用于区分「取消」与「清除」按钮语义
    onDismissRequest: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismissRequest ?: onDismiss) {
        Column(
            Modifier.fillMaxWidth().shadow(24.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(CardBg).padding(16.dp),
        ) {
            Text(title, fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
            if (body != null) {
                // weight + fill=false：窗口变矮（横屏/分屏/大字体）时先保证底部按钮高度，正文在剩余空间内滚动
                Column(
                    Modifier.weight(1f, fill = false).padding(top = 6.dp)
                        .heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text(body, fontSize = 12.5.sp, lineHeight = 20.sp, color = Mut)
                }
            }
            if (content != null) { Spacer(Modifier.height(8.dp)); content() }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (dismissText != null) {
                    WzBtn(dismissText, onDismiss, Modifier.weight(1f), kind = WzBtnKind.Line)
                }
                WzBtn(confirmText, onConfirm, Modifier.weight(1f), enabled = confirmEnabled)
            }
        }
    }
}

/** 单选项行（原型 .opt）：选中描边强调色 + 强调底色，左侧单选圆点 */
@Composable
fun WzOptionRow(
    title: String,
    sub: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) AccSoft else Surface2)
            .then(if (selected) Modifier.border(1.dp, Acc, RoundedCornerShape(16.dp)) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(18.dp).clip(CircleShape).background(CardBg).border(1.5.dp, if (selected) Acc else Line2, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).background(Acc, CircleShape))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Txt)
            if (!sub.isNullOrBlank()) Text(sub, fontSize = 11.sp, color = Mut, modifier = Modifier.padding(top = 1.dp))
        }
        if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = trailing)
    }
}

/** 胶囊小按钮（原型 .chip）：未选 surface2，选中强调色 */
@Composable
fun WzChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(if (selected) Acc else Surface2)
            .alpha(if (enabled) 1f else 0.55f)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) AccInk else Mut, maxLines = 1) }
}
