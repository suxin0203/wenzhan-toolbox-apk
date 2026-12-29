package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHistoryTest {

    private val MIN = 60_000L
    private fun p(min: Long, soc: Int, chg: Boolean) = BatteryHistory.Point(min * MIN, soc, chg)

    @Test fun chargingWhileOpenStaysOneSessionAndContinuesAcrossGaps() {
        // 上次在充 + 这次仍充（中间隔 2 小时没打开）→ 同一段连续充电
        val pts = listOf(p(0, 60, true), p(120, 75, true), p(240, 88, true))
        val s = BatteryHistory.sessions(pts)
        assertEquals(1, s.size)
        assertEquals(0L, s[0].start)
        assertEquals(240 * MIN, s[0].end)
    }

    @Test fun sessionEndsAtTheOpenTimeWhenNotChargingAnymore() {
        // 上次在充；这次打开已不在充电（哪怕中间骑过、电量掉了）→ 结束点记在这次打开时刻
        val pts = listOf(p(0, 60, true), p(120, 82, true), p(240, 76, false))
        val s = BatteryHistory.sessions(pts)
        assertEquals(1, s.size)
        assertEquals(0L, s[0].start)
        assertEquals(240 * MIN, s[0].end)
    }

    @Test fun newSessionStartsAfterIdle() {
        val pts = listOf(
            p(0, 60, true), p(60, 70, false),   // 第一段 0~60
            p(120, 68, false),
            p(180, 69, true), p(240, 74, true), // 第二段 180~240
            p(300, 72, false),                  // 结束于 300
            p(360, 74, true),                   // 第三段，之后一直没打开 → 结束停在最后一次充电点
        )
        val s = BatteryHistory.sessions(pts)
        assertEquals(3, s.size)
        assertEquals(0L, s[0].start); assertEquals(60 * MIN, s[0].end)
        assertEquals(180 * MIN, s[1].start); assertEquals(300 * MIN, s[1].end)
        assertEquals(360 * MIN, s[2].start); assertEquals(360 * MIN, s[2].end)
    }

    @Test fun idlePointsNeverCreateSession() {
        val pts = listOf(p(0, 79, false), p(30, 78, false), p(60, 77, false))
        assertTrue(BatteryHistory.sessions(pts).isEmpty())
    }

    @Test fun shouldRecordThrottlesSameValueButKeepsStateChanges() {
        val last = p(0, 79, false)
        assertTrue(BatteryHistory.shouldRecord(null, 79, false, 0))
        assertFalse(BatteryHistory.shouldRecord(last, 79, false, 3 * MIN))
        assertFalse(BatteryHistory.shouldRecord(last, 79, false, 4 * MIN))
        assertTrue(BatteryHistory.shouldRecord(last, 79, false, 5 * MIN))
        // 电量变化也受 5 分钟下限约束（避免密集采样点糊成一片）
        assertFalse(BatteryHistory.shouldRecord(last, 78, false, 30_000))
        assertFalse(BatteryHistory.shouldRecord(last, 78, false, MIN))
        assertTrue(BatteryHistory.shouldRecord(last, 78, false, 5 * MIN))
        // 充电状态变化：尽快记录（防抖 5 秒）
        assertFalse(BatteryHistory.shouldRecord(last, 79, true, 2_000))
        assertTrue(BatteryHistory.shouldRecord(last, 79, true, 6_000))
    }
}
