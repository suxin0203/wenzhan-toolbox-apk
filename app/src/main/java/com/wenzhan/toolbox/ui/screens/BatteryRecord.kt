package com.wenzhan.toolbox.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wenzhan.toolbox.core.battery.BatteryHistory
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzDialog
import com.wenzhan.toolbox.ui.components.WzLink
import com.wenzhan.toolbox.ui.components.WzSegs
import com.wenzhan.toolbox.ui.components.WzSheet
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Line
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val DAY_MS = 24L * 3600 * 1000

/**
 * 首页「电量记录」卡：标题 + 24 小时曲线（无统计、无说明文字，保持简约）。
 * 只在有数据时显示曲线；无数据只显示一行「还没有电量记录」。
 */
@Composable
fun BatteryRecordCard(sn: String, modifier: Modifier = Modifier) {
    val tick by BatteryHistory.tick.collectAsStateWithLifecycle()
    val now = remember(tick) { System.currentTimeMillis() }
    val points = remember(sn, tick) { BatteryHistory.points(sn, DAY_MS, now) }
    val continuity = remember(tick) { BatteryHistory.continuityMs() }
    var showSheet by remember { mutableStateOf(false) }

    WzCard(modifier = modifier, padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("电量记录", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Txt, modifier = Modifier.weight(1f))
            WzLink("24 小时 ›", onClick = { showSheet = true }, fontSize = 11.5.sp)
        }
        if (points.isEmpty()) {
            Text(
                "还没有电量记录", fontSize = 12.5.sp, color = Mut,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
            )
        } else {
            HistoryChart(
                points = points, from = now - DAY_MS, to = now, continuityMs = continuity,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(136.dp),
            )
        }
    }

    if (showSheet) BatteryRecordSheet(sn = sn, onDismiss = { showSheet = false })
}

@Composable
private fun BatteryRecordSheet(sn: String, onDismiss: () -> Unit) {
    val tick by BatteryHistory.tick.collectAsStateWithLifecycle()
    var range by remember { mutableIntStateOf(0) } // 0=24小时 1=7天
    var confirmClear by remember { mutableStateOf(false) }
    val now = remember(tick, range) { System.currentTimeMillis() }
    val window = if (range == 0) DAY_MS else 7 * DAY_MS
    val points = remember(sn, tick, range) { BatteryHistory.points(sn, window, now) }
    val continuity = remember(tick) { BatteryHistory.continuityMs() }

    WzSheet(onDismiss = onDismiss, title = "电量记录") {
        WzSegs(
            items = listOf("24 小时", "7 天"), selected = range,
            onSelect = { range = it }, modifier = Modifier.fillMaxWidth(), small = true,
        )
        Spacer(Modifier.height(8.dp))
        HistoryChart(
            points = points, from = now - window, to = now, continuityMs = continuity,
            modifier = Modifier.fillMaxWidth().height(170.dp),
        )
        if (points.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                WzLink("清除本电池记录", onClick = { confirmClear = true }, color = Bad, fontSize = 12.sp)
            }
        }
    }

    if (confirmClear) {
        WzDialog(
            title = "清除本电池记录？",
            body = "只删除这块电池的本地电量记录，不可恢复。",
            confirmText = "清除",
            onConfirm = {
                confirmClear = false
                BatteryHistory.clear(sn)
                onDismiss()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

private data class ChartPt(val t: Long, val soc: Int, val chg: Boolean, val x: Float, val y: Float)

/**
 * 电量曲线：
 * - 普通采样点：相邻点间隔超过 [continuityMs]（中间没记录）就断开，不连线；
 * - 充电中：按「打开即标记」规则，连续充电（含跨断档）用绿色线连起来，并用浅绿底带标出会话区间
 *   （上次在充、这次打开已停 → 底带结束在这次打开的时刻）。
 * - 只有采样点才有圆点；绿色 = 那一刻在充电，灰色 = 静置。
 */
@Composable
private fun HistoryChart(
    points: List<BatteryHistory.Point>,
    from: Long,
    to: Long,
    continuityMs: Long,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val cAcc = Acc
    val cMut = Mut
    val cDim = Dim
    val cLine = Line
    val cCard = CardBg
    val labelStyle = remember(cDim) {
        TextStyle(fontSize = 9.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = cDim)
    }
    val hmFmt = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }
    val mdFmt = remember { SimpleDateFormat("M/d", Locale.CHINA) }

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val padL = 2.dp.toPx()
        val padR = 34.dp.toPx()
        val padT = 8.dp.toPx()
        val padB = 18.dp.toPx()
        val plotW = w - padL - padR
        val plotH = h - padT - padB

        if (points.isEmpty()) {
            val lay = measurer.measure(AnnotatedString("暂无记录"), style = labelStyle.copy(fontSize = 11.sp))
            drawText(lay, topLeft = Offset((w - lay.size.width) / 2f, (h - lay.size.height) / 2f))
            return@Canvas
        }

        val minSoc = points.minOf { it.soc }
        var yMin = ((minSoc - 6).coerceAtLeast(0) / 10) * 10
        if (yMin > 80) yMin = 80
        if (yMin > minSoc - 4) yMin = maxOf(0, (minSoc / 10) * 10 - 10)
        val yMax = 100
        val span = (to - from).coerceAtLeast(1L)

        fun xOf(t: Long): Float = padL + (t - from).toFloat() / span.toFloat() * plotW
        fun yOf(s: Int): Float = padT + (yMax - s).toFloat() / (yMax - yMin).toFloat() * plotH

        val pts = points.map { ChartPt(it.t, it.soc, it.chg, xOf(it.t), yOf(it.soc)) }

        // Y 网格 + 标签
        val mid = ((yMax + yMin) / 2f / 5f).roundToInt() * 5
        val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))
        listOf(yMax, mid, yMin).forEachIndexed { idx, v ->
            val y = yOf(v)
            drawLine(
                color = cLine, start = Offset(padL, y), end = Offset(padL + plotW, y),
                strokeWidth = 1.dp.toPx(), pathEffect = if (idx == 1) dash else null,
            )
            val lay = measurer.measure(AnnotatedString("$v%"), labelStyle)
            drawText(lay, topLeft = Offset(padL + plotW + 4.dp.toPx(), y - lay.size.height / 2f))
        }

        // 充电会话底带（按「打开即标记」规则）
        val sessions = BatteryHistory.sessions(points)
        sessions.forEach { s ->
            var x1 = xOf(s.start).coerceIn(padL, padL + plotW)
            var x2 = xOf(s.end).coerceIn(padL, padL + plotW)
            if (x2 - x1 < 2.dp.toPx()) x2 = (x1 + 2.dp.toPx()).coerceAtMost(padL + plotW)
            if (x2 > x1) {
                drawRoundRect(
                    color = cAcc.copy(alpha = 0.09f),
                    topLeft = Offset(x1, padT),
                    size = Size(x2 - x1, plotH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
        }

        fun smoothPath(seq: List<ChartPt>): Path {
            val path = Path()
            if (seq.isEmpty()) return path
            path.moveTo(seq[0].x, seq[0].y)
            if (seq.size == 1) return path
            if (seq.size == 2) { path.lineTo(seq[1].x, seq[1].y); return path }
            for (i in 0 until seq.size - 1) {
                val p0 = seq.getOrElse(i - 1) { seq[i] }
                val p1 = seq[i]
                val p2 = seq[i + 1]
                val p3 = seq.getOrElse(i + 2) { p2 }
                val c1x = p1.x + (p2.x - p0.x) / 6f
                val c1y = p1.y + (p2.y - p0.y) / 6f
                val c2x = p2.x - (p3.x - p1.x) / 6f
                val c2y = p2.y - (p3.y - p1.y) / 6f
                path.cubicTo(c1x, c1y, c2x, c2y, p2.x, p2.y)
            }
            return path
        }

        fun areaOf(seq: List<ChartPt>): Path {
            val p = smoothPath(seq)
            val bottom = padT + plotH
            p.lineTo(seq.last().x, bottom)
            p.lineTo(seq.first().x, bottom)
            p.close()
            return p
        }

        // 普通连续段（间隔 > continuityMs 断开）
        val runs = ArrayList<List<ChartPt>>()
        var cur = ArrayList<ChartPt>()
        cur.add(pts[0])
        for (i in 1 until pts.size) {
            if (pts[i].t - pts[i - 1].t > continuityMs) {
                if (cur.size > 1) runs.add(cur)
                cur = ArrayList()
            }
            cur.add(pts[i])
        }
        if (cur.size > 1) runs.add(cur)
        val areaBrush = Brush.verticalGradient(
            colors = listOf(cAcc.copy(alpha = 0.16f), cAcc.copy(alpha = 0f)),
            startY = padT, endY = padT + plotH,
        )
        runs.forEach { run ->
            drawPath(areaOf(run), brush = areaBrush)
            drawPath(
                smoothPath(run), color = cMut.copy(alpha = 0.55f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        // 充电段：前后采样点都在充电就默认连续（中间没打开也算连续，跨断档照样连线）
        val chgRuns = ArrayList<List<ChartPt>>()
        var cr: ArrayList<ChartPt>? = null
        pts.forEach { p ->
            if (p.chg) {
                if (cr == null) cr = ArrayList()
                cr!!.add(p)
            } else if (cr != null) {
                if (cr!!.size > 1) chgRuns.add(cr!!)
                cr = null
            }
        }
        cr?.let { if (it.size > 1) chgRuns.add(it) }
        val chgBrush = Brush.verticalGradient(
            colors = listOf(cAcc.copy(alpha = 0.30f), cAcc.copy(alpha = 0f)),
            startY = padT, endY = padT + plotH,
        )
        chgRuns.forEach { run ->
            drawPath(areaOf(run), brush = chgBrush)
            drawPath(
                smoothPath(run), color = cAcc,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        // 点（绿色=那一刻在充电，灰色=静置；最后一个点带光圈）
        val last = pts.last()
        drawCircle(color = cAcc.copy(alpha = 0.16f), radius = 10.dp.toPx(), center = Offset(last.x, last.y))
        pts.forEach { p ->
            val isLast = p === last
            val radius = when {
                isLast -> 3.8.dp.toPx()
                p.chg -> 3.1.dp.toPx()
                else -> 2.9.dp.toPx()
            }
            drawCircle(color = cCard, radius = radius + 1.4.dp.toPx(), center = Offset(p.x, p.y))
            drawCircle(color = if (p.chg) cAcc else cMut, radius = radius, center = Offset(p.x, p.y))
        }

        // X 轴刻度
        val longSpan = span > 2 * DAY_MS
        val xStyle = labelStyle
        for (i in 0..4) {
            val t = from + span * i / 4
            val label = if (i == 4) "现在" else if (longSpan) mdFmt.format(Date(t)) else hmFmt.format(Date(t))
            val lay = measurer.measure(AnnotatedString(label), xStyle)
            val lx = when (i) {
                0 -> padL
                4 -> padL + plotW - lay.size.width
                else -> padL + plotW * i / 4f - lay.size.width / 2f
            }
            drawText(lay, topLeft = Offset(lx, h - lay.size.height - 1.dp.toPx()))
        }
    }
}
