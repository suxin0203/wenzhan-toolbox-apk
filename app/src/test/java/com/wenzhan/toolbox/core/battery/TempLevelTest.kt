package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

class TempLevelTest {

    private fun lv(v: Double?) = BatteryFormat.tempLevel(v)

    @Test fun unknownAndNaN() {
        assertEquals(BatteryFormat.TempLevel.UNKNOWN, lv(null))
        assertEquals(BatteryFormat.TempLevel.UNKNOWN, lv(Double.NaN))
    }

    @Test fun coldBelow12() {
        assertEquals(BatteryFormat.TempLevel.COLD, lv(-5.0))
        assertEquals(BatteryFormat.TempLevel.COLD, lv(0.0))
        assertEquals(BatteryFormat.TempLevel.COLD, lv(11.9))
    }

    @Test fun okFrom12ToBelow45() {
        assertEquals(BatteryFormat.TempLevel.OK, lv(12.0))
        assertEquals(BatteryFormat.TempLevel.OK, lv(25.0))
        assertEquals(BatteryFormat.TempLevel.OK, lv(44.9))
    }

    @Test fun warnFrom45ToBelow60() {
        assertEquals(BatteryFormat.TempLevel.WARN, lv(45.0))
        assertEquals(BatteryFormat.TempLevel.WARN, lv(59.9))
    }

    @Test fun badFrom60() {
        assertEquals(BatteryFormat.TempLevel.BAD, lv(60.0))
        assertEquals(BatteryFormat.TempLevel.BAD, lv(85.0))
    }

    @Test fun infinity() {
        assertEquals(BatteryFormat.TempLevel.BAD, lv(Double.POSITIVE_INFINITY))
        assertEquals(BatteryFormat.TempLevel.COLD, lv(Double.NEGATIVE_INFINITY))
    }

    @Test fun chargePhaseBoundaries() {
        assertEquals(0, BatteryFormat.chargePhase(0))
        assertEquals(0, BatteryFormat.chargePhase(94))
        assertEquals(1, BatteryFormat.chargePhase(95))
        assertEquals(1, BatteryFormat.chargePhase(99))
        assertEquals(2, BatteryFormat.chargePhase(100))
        assertEquals(2, BatteryFormat.chargePhase(120))
    }

    @Test fun estFullRemainParsing() {
        assertEquals(null, BatteryFormat.estFullRemainMinutes(""))
        assertEquals(null, BatteryFormat.estFullRemainMinutes("abc"))
        assertEquals(null, BatteryFormat.estFullRemainMinutes("0"))
        assertEquals(95, BatteryFormat.estFullRemainMinutes("95"))
        assertEquals("1 小时 35 分", BatteryFormat.estFullRemainText("95"))
        assertEquals("45 分", BatteryFormat.estFullRemainText("45"))
        assertEquals("2 小时", BatteryFormat.estFullRemainText("120"))
    }
}
