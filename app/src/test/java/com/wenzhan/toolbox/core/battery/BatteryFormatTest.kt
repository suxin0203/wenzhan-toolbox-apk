package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    // ---------- v0.8.x 充电模式（首页 F1 定稿） ----------

    @Test
    fun estFullRemainMinutes_parsesOrNone() {
        assertEquals(80, BatteryFormat.estFullRemainMinutes("80"))
        assertEquals(80, BatteryFormat.estFullRemainMinutes(" 80.7 ")) // 小数/空白按分钟取整
        assertNull(BatteryFormat.estFullRemainMinutes("-"))
        assertNull(BatteryFormat.estFullRemainMinutes(""))
        assertNull(BatteryFormat.estFullRemainMinutes("0")) // 0 视为无效，不显示时刻
        assertNull(BatteryFormat.estFullRemainMinutes("-5"))
    }

    @Test
    fun estFullClock_addsMinutesToNow() {
        // 13:15 + 80 分钟 = 14:35
        val now = java.util.Calendar.getInstance().apply {
            clear(); set(2026, java.util.Calendar.DECEMBER, 28, 13, 15, 0)
        }.timeInMillis
        assertEquals("14:35", BatteryFormat.estFullClock("80", now))
        // 23:50 + 20 分钟跨天 → 00:10
        val late = java.util.Calendar.getInstance().apply {
            clear(); set(2026, java.util.Calendar.DECEMBER, 28, 23, 50, 0)
        }.timeInMillis
        assertEquals("00:10", BatteryFormat.estFullClock("20", late))
        assertNull(BatteryFormat.estFullClock("-", now))
    }

    @Test
    fun estFullRemainText_formats() {
        assertEquals("1 小时 20 分", BatteryFormat.estFullRemainText("80"))
        assertEquals("2 小时", BatteryFormat.estFullRemainText("120"))
        assertEquals("45 分", BatteryFormat.estFullRemainText("45"))
        assertNull(BatteryFormat.estFullRemainText("--"))
    }

    @Test
    fun chargePhase_thresholds() {
        assertEquals(0, BatteryFormat.chargePhase(62))
        assertEquals(1, BatteryFormat.chargePhase(95)) // 涓流 / 即将充满
        assertEquals(1, BatteryFormat.chargePhase(99))
        assertEquals(2, BatteryFormat.chargePhase(100))
    }

    @Test
    fun wattFontSize_shrinksOnFourDigits() {
        assertEquals(26f, BatteryFormat.wattFontSizeSp(999))
        assertEquals(20f, BatteryFormat.wattFontSizeSp(1000))
        assertEquals(20f, BatteryFormat.wattFontSizeSp(1660)) // 83V × 20A 上限
    }
}
