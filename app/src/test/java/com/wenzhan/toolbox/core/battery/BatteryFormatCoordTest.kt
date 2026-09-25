package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryFormatCoordTest {

    @Test
    fun coord_sixDecimals() {
        // 全精度坐标（虚构值，格式与真实上报一致）→ 6 位小数；不收录真实位置
        assertEquals(
            "45.678901, 22.345679",
            BatteryFormat.coordText(45.67890123456789, 22.345678901234567)
        )
    }

    @Test
    fun coord_trailingZerosKept() {
        assertEquals("78.000000, 0.000000", BatteryFormat.coordText(78.0, 0.0))
    }
}
