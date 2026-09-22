package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryFormatCoordTest {

    @Test
    fun coord_sixDecimals() {
        // 用户真机截图的原始全精度坐标 → 6 位小数
        assertEquals(
            "103.914448, 30.644413",
            BatteryFormat.coordText(103.91444764698065, 30.64441267876811)
        )
    }

    @Test
    fun coord_trailingZerosKept() {
        assertEquals("78.000000, 0.000000", BatteryFormat.coordText(78.0, 0.0))
    }
}
