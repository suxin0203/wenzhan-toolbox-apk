package com.wenzhan.toolbox.core.niu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 车型→协议族对照表:数量、无重名、热门集完备。 */
class NiuModelsTest {

    @Test
    fun 车型名不允许重复() {
        val labels = NiuModels.ALL.map { it.label }
        assertEquals("存在重复车型名", labels.size, labels.toSet().size)
    }

    @Test
    fun 串口与485车型数量正确() {
        val uart = NiuModels.all(NiuProtocolFamily.UART_SINGLE_WIRE)
        val rs485 = NiuModels.all(NiuProtocolFamily.RS485)
        // 串口:用户清单 17 款 + 热门 2026 新款 3 款(NX马拉松2025/MT Sport/NXT2 2026)
        assertEquals(20, uart.size)
        // 485:用户清单 17 款 + NX风速(2026 实测归入) 等 4 款热门并存
        assertEquals(21, rs485.size)
        assertTrue(uart.all { it.family == NiuProtocolFamily.UART_SINGLE_WIRE })
        assertTrue(rs485.all { it.family == NiuProtocolFamily.RS485 })
    }

    @Test
    fun 热门车型_串口六款_485六款() {
        assertEquals(6, NiuModels.popular(NiuProtocolFamily.UART_SINGLE_WIRE).size)
        assertEquals(6, NiuModels.popular(NiuProtocolFamily.RS485).size)
        // 热门必须是全量列表的子集
        val allLabels = NiuModels.ALL.map { it.label }.toSet()
        for (m in NiuModels.ALL.filter { it.popular }) {
            assertTrue(allLabels.contains(m.label))
        }
    }

    @Test
    fun 用户举例的车型归类正确() {
        // NX风速 (2026):2026-09-23 真车实测 485 配置帧写入有效 → 归 485
        assertEquals(NiuProtocolFamily.RS485, NiuModels.byLabel("NX风速 (2026)")!!.family)
        assertEquals(NiuProtocolFamily.UART_SINGLE_WIRE, NiuModels.byLabel("FX风速 (2025)")!!.family)
        assertEquals(NiuProtocolFamily.RS485, NiuModels.byLabel("NQi GT")!!.family)
        assertEquals(NiuProtocolFamily.RS485, NiuModels.byLabel("MQiL")!!.family)
        assertEquals(NiuProtocolFamily.UART_SINGLE_WIRE, NiuModels.byLabel("U1E")!!.family)
    }

    @Test
    fun byLabel_未知名返回null() {
        assertNull(NiuModels.byLabel("不存在的车型"))
    }
}
