package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

/** 换算公式与官方小程序对照（2026-09-11 用户真机截图核对）。 */
class BatteryFormatTest {

    @Test
    fun temp_minus40() {
        // 官方: tempeArr[0] - 40；抓包原始 "63,64" → 23°C
        assertEquals("23", BatteryFormat.tempC("63,64"))
        assertEquals("22", BatteryFormat.tempC("62,64"))
        assertEquals("--", BatteryFormat.tempC("--"))
    }

    @Test
    fun mosTemp_sameOffset() {
        assertEquals("25", BatteryFormat.tempC("65,63"))
    }

    @Test
    fun voltage_ceilDiv100() {
        // 官方: ceil(raw/100)
        assertEquals("81", BatteryFormat.voltageV("8100"))
        assertEquals("80", BatteryFormat.voltageV("8000"))
        assertEquals("81", BatteryFormat.voltageV("8010")) // 80.1 → ceil 81
    }

    @Test
    fun capacity_ceilDiv100() {
        // 官方: ceil(raw/100)；截图 43Ah 验证
        assertEquals("43", BatteryFormat.capacityAh("4234"))
        assertEquals("43", BatteryFormat.capacityAh("4300"))
    }

    @Test
    fun current_minus6000Div100() {
        // 官方: (raw-6000)/100；静止 raw=6000 → 0A（官方截图验证）
        assertEquals("0", BatteryFormat.currentA("6000"))
        assertEquals("10", BatteryFormat.currentA("7000"))
        assertEquals("1.23", BatteryFormat.currentA("6123"))
        assertEquals("--", BatteryFormat.currentA("-"))
    }

    @Test
    fun chargeWatt_currentTimesVoltage() {
        // 官方: chargePowers = 电流A × 电压V
        assertEquals("98", BatteryFormat.chargeWatt("6123", "8000"))
        assertEquals("0", BatteryFormat.chargeWatt("6000", "8100"))
    }
}
