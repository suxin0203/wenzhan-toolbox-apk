package com.wenzhan.toolbox.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.materialIcon

/**
 * 自绘横向圆润电池图标（v0.7.1 用户反馈：BatteryFull 竖版太瘦太高，与齿轮/积木的方圆感不协调）。
 * 横向圆角机身 14.5x10.5 + 正极帽，总比例约 1.7:1，无内部细节（实心简约风）。
 */
private var _roundedBattery: ImageVector? = null

val RoundedBattery: ImageVector
    get() {
        if (_roundedBattery != null) return _roundedBattery!!
        _roundedBattery = materialIcon(name = "Filled.RoundedBattery") {
            path(
                fill = SolidColor(Color(0xFF000000)),
                pathFillType = PathFillType.NonZero,
            ) {
                // 机身：x 2→16.5, y 6.75→17.25, 圆角 2.5
                moveTo(4.5f, 6.75f)
                horizontalLineTo(14f)
                arcToRelative(2.5f, 2.5f, 0f, false, true, 2.5f, 2.5f)
                verticalLineTo(14.75f)
                arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, 2.5f)
                horizontalLineTo(4.5f)
                arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, -2.5f)
                verticalLineTo(9.25f)
                arcToRelative(2.5f, 2.5f, 0f, false, true, 2.5f, -2.5f)
                close()
                // 正极帽：x 17.75→20.5, y 9.25→14.75, 圆角 1.25
                moveTo(19f, 9.25f)
                horizontalLineTo(19.25f)
                arcToRelative(1.25f, 1.25f, 0f, false, true, 1.25f, 1.25f)
                verticalLineTo(13.5f)
                arcToRelative(1.25f, 1.25f, 0f, false, true, -1.25f, 1.25f)
                horizontalLineTo(19f)
                arcToRelative(1.25f, 1.25f, 0f, false, true, -1.25f, -1.25f)
                verticalLineTo(10.5f)
                arcToRelative(1.25f, 1.25f, 0f, false, true, 1.25f, -1.25f)
                close()
            }
        }
        return _roundedBattery!!
    }
