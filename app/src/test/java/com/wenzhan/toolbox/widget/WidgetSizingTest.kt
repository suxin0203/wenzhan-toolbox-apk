package com.wenzhan.toolbox.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizingTest {

    @Test fun defaultWidgetPercentIsReasonablyLarge() {
        val s = BatteryWidget.smartSizes(250, 110, large = true, charging = false, metricsShown = true, subShown = false)
        assertTrue("default 4x2 percent should be ~54dp, got ${s.socDp}", s.socDp in 48f..60f)
        assertEquals(s.socDp * 0.32f, s.unitDp, 0.01f)
    }

    @Test fun resizedWiderAndTallerGrowsPercent() {
        val base = BatteryWidget.smartSizes(250, 110, large = true, charging = false, metricsShown = true, subShown = false)
        val wide = BatteryWidget.smartSizes(360, 180, large = true, charging = false, metricsShown = true, subShown = false)
        val taller = BatteryWidget.smartSizes(250, 200, large = true, charging = false, metricsShown = true, subShown = false)
        assertTrue("wide+tall 360x180 must be much bigger: ${wide.socDp} vs ${base.socDp}", wide.socDp > base.socDp + 40f)
        assertTrue("tall 250x200 must grow: ${taller.socDp} vs ${base.socDp}", taller.socDp > base.socDp + 30f)
        assertTrue("secondary text grows too", wide.metricsDp > base.metricsDp + 3f)
    }

    @Test fun heightCapsWhenOnlyWidthGrows() {
        val base = BatteryWidget.smartSizes(250, 110, large = true, charging = false, metricsShown = true, subShown = false)
        val veryWide = BatteryWidget.smartSizes(500, 110, large = true, charging = false, metricsShown = true, subShown = false)
        assertEquals(base.socDp, veryWide.socDp, 0.5f)
        // 4 倍宽 2 倍高：字号上限 150dp / 160dp，不会无穷大
        val huge = BatteryWidget.smartSizes(1000, 400, large = true, charging = false, metricsShown = true, subShown = false)
        assertTrue(huge.socDp <= 150.01f)
    }

    @Test fun chargingLineShrinksPercentSoEverythingFits() {
        val idle = BatteryWidget.smartSizes(250, 110, large = true, charging = false, metricsShown = true, subShown = false)
        val charging = BatteryWidget.smartSizes(250, 110, large = true, charging = true, metricsShown = true, subShown = false)
        assertTrue("charging adds a line so percent must shrink a bit", charging.socDp < idle.socDp)
        // 仍要给百分比留出足够空间
        assertTrue(charging.socDp > 34f)
    }

    @Test fun noDataSubUsesSameCenteredPercent() {
        val noData = BatteryWidget.smartSizes(250, 110, large = true, charging = false, metricsShown = false, subShown = true)
        assertTrue(noData.socDp > 40f)
        assertTrue(noData.subDp > 8f)
    }

    @Test fun tinyWidgetNeverBelowReadableMinimum() {
        val tiny = BatteryWidget.smartSizes(120, 50, large = false, charging = true, metricsShown = true, subShown = false)
        assertTrue(tiny.socDp >= 22f)
        assertTrue(tiny.unitDp >= 7f)
    }

    @Test fun bleWidgetScalesWithSize() {
        val base = BleWidget.bleSizes(250, 110, large = true)
        val big = BleWidget.bleSizes(360, 180, large = true)
        val compact = BleWidget.bleSizes(180, 90, large = false)
        assertTrue(base.socDp in 48f..60f)
        assertTrue(big.socDp > base.socDp + 40f)
        assertTrue(compact.socDp >= 22f)
        assertTrue(big.subDp > base.subDp + 3f)
        assertEquals(big.socDp * 0.32f, big.unitDp, 0.01f)
    }
}
