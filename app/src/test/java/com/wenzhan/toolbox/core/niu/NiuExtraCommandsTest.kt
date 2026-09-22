package com.wenzhan.toolbox.core.niu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 教程扩展指令回归测试(2026-09 教程图片,十进制抄录逐字节断言)。
 * 覆盖:一线通其他功能 8 条、485 容量配置 2 条、485 电压+电流码泛化。
 */
class NiuExtraCommandsTest {

    private fun dec(dec: List<Int>): ByteArray = dec.map { it.toByte() }.toByteArray()

    // ---- 一线通其他功能(教程第1图) ----

    @Test
    fun 解限速和报警音_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 87, 26, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.UNLOCK_SPEED_ALARM))
    }

    @Test
    fun 限速并打开超速报警音_与教程一致() {
        val expected = dec(listOf(67, 84, 56, 87, 26, 35, 31, 13, 34, 61, 30, 60, 22, 77, 41, 96, 87, 26, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.LIMIT_SPEED_ALARM_ON))
    }

    @Test
    fun 解除仪表25码上限_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 84, 26, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.DASH_25_REMOVE))
    }

    @Test
    fun 恢复仪表25码上限_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 84, 25, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.DASH_25_RESTORE))
    }

    @Test
    fun 单独解报警音_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 86, 29, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.ALARM_ONLY_OFF))
    }

    @Test
    fun 单独解限速_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 86, 28, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.SPEED_ONLY_UNLOCK))
    }

    @Test
    fun X3车型解限速_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 22, 12, 44, 33, 61, 62, 92, 28, 23, 54, 22, 79, 87, 26, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.X3_UNLOCK_SPEED))
    }

    @Test
    fun X3车型限速_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 22, 12, 44, 33, 61, 62, 92, 28, 23, 54, 22, 79, 87, 27, 35, 31))
        assertArrayEquals(expected, NiuFrames.buildExtra(ExtraCommand.X3_LIMIT_SPEED))
    }

    // ---- 485 容量配置(教程第1图) ----

    @Test
    fun 配置容量39点5Ah_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 38, 86, 39, 50, 26))
        assertArrayEquals(expected, NiuFrames.buildCapacity(CapacityLevel.AH39_5))
    }

    @Test
    fun 配置容量23Ah_与教程一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 38, 86, 23, 0, 26))
        assertArrayEquals(expected, NiuFrames.buildCapacity(CapacityLevel.AH23))
    }

    // ---- 485 电压+电流码泛化(教程第7图规律) ----

    @Test
    fun 电流码对照表_与教程一致() {
        // 26安=03, 35安=08, 38安=06, 45安=0C, 48安=07
        assertEquals(0x03, CurrentCode.fromAh(26)!!.code)
        assertEquals(0x08, CurrentCode.fromAh(35)!!.code)
        assertEquals(0x06, CurrentCode.fromAh(38)!!.code)
        assertEquals(0x0C, CurrentCode.fromAh(45)!!.code)
        assertEquals(0x07, CurrentCode.fromAh(48)!!.code)
        assertNull(CurrentCode.fromAh(20))
    }

    @Test
    fun 泛化485帧_48V加45A_与教程示例一致() {
        // 教程第7图:"48伏45安的, 67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 02 0C 26"
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 39, 87, 2, 12, 26))
        assertArrayEquals(expected, NiuFrames.buildConfig485(VoltageLevel.V48, CurrentCode.A45))
    }

    @Test
    fun 泛化485帧_72V加45A_与教程实操截图一致() {
        // 教程第2图手动发送:… 87 05 0C 26
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 39, 87, 5, 12, 26))
        assertArrayEquals(expected, NiuFrames.buildConfig485(VoltageLevel.V72, CurrentCode.A45))
    }

    @Test
    fun 旧版485调压帧等价于默认26Ah配置() {
        for (v in VoltageLevel.entries) {
            assertArrayEquals(
                NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, v),
                NiuFrames.buildConfig485(v, CurrentCode.A26),
            )
        }
    }

    // ---- 解析器覆盖新帧 ----

    @Test
    fun 解析器识别全部其他功能帧() {
        for (cmd in ExtraCommand.entries) {
            val r = NiuFrameParser.parse(NiuFrames.buildExtra(cmd))
            assertEquals(NiuFrameParser.Result.Extra(cmd), r)
        }
    }

    @Test
    fun 解析器识别容量帧() {
        for (cap in CapacityLevel.entries) {
            val r = NiuFrameParser.parse(NiuFrames.buildCapacity(cap))
            assertEquals(NiuFrameParser.Result.Capacity(cap), r)
        }
    }

    @Test
    fun 新帧与旧调压帧互不冲突() {
        val all = mutableListOf<ByteArray>()
        for (f in NiuProtocolFamily.entries) for (v in VoltageLevel.entries) all.add(NiuFrames.buildSetVoltage(f, v))
        for (c in ExtraCommand.entries) all.add(NiuFrames.buildExtra(c))
        for (cap in CapacityLevel.entries) all.add(NiuFrames.buildCapacity(cap))
        val hexes = all.map { HexCodec.toHex(it, "") }
        assertEquals("已知帧之间出现完全相同的字节序列", hexes.size, hexes.toSet().size)
    }

    @Test
    fun describe_其他功能与容量() {
        assertEquals(
            "一线通·单独解限速",
            NiuFrameParser.describe(NiuFrames.buildExtra(ExtraCommand.SPEED_ONLY_UNLOCK)),
        )
        assertEquals(
            "485·配置容量39.5Ah",
            NiuFrameParser.describe(NiuFrames.buildCapacity(CapacityLevel.AH39_5)),
        )
    }

    // ---- GATT 结构识别(用户 NX 风速尾段 52 / 教程样机 51 均须命中) ----

    @Test
    fun GattMatcher_教程样机UUID命中基型() {
        assertTrue(NiuGattMatcher.isNiuService("8ec94e30-f315-4f60-9fb8-838830daea51"))
    }

    @Test
    fun GattMatcher_用户风速尾段52也命中基型() {
        // 用户只记得尾段 52,前段不确定:基型前缀+中段命中即可,尾段任意
        assertTrue(NiuGattMatcher.isNiuService("8ec94e30-f315-4f60-9fb8-838830daea52"))
        assertTrue(NiuGattMatcher.isNiuService("8ec94e31-f315-4f60-9fb8-838830daea52"))
    }

    @Test
    fun GattMatcher_标准服务不误判() {
        assertTrue(!NiuGattMatcher.isNiuService("00001800-0000-1000-8000-00805f9b34fb"))
        assertTrue(!NiuGattMatcher.isNiuService("61751276-fdd6-11ed-be56-0242ac120002"))
    }

    @Test
    fun GattMatcher_按属性挑收发特征_模拟风速实机结构() {
        // 服务 8ec94e3X 下两个特征:notify 第1个,write 第2个(教程样机结构)
        val chars = mapOf(
            "8ec94e31-f315-4f60-9fb8-838830daea52" to setOf("notify", "read"),
            "8ec94e32-f315-4f60-9fb8-838830daea52" to setOf("write", "read", "write_no_response"),
        )
        assertEquals("8ec94e31-f315-4f60-9fb8-838830daea52", NiuGattMatcher.pickNotify(chars))
        assertEquals("8ec94e32-f315-4f60-9fb8-838830daea52", NiuGattMatcher.pickWrite(chars))
    }

    @Test
    fun GattMatcher_基型不命中时回退含可写特征的服务() {
        val services = mapOf(
            "00001800-0000-1000-8000-00805f9b34fb" to mapOf("2a00" to setOf("read", "write")),
            "aaaaaaaa-bbbb-cccc-dddd-eeeeffff0000" to mapOf(
                "…-n" to setOf("notify"),
                "…-w" to setOf("write_no_response"),
            ),
        )
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeffff0000", NiuGattMatcher.pickService(services))
    }

    @Test
    fun GattMatcher_基型命中优先于回退() {
        val niu = mapOf("8ec94e30-f315-4f60-9fb8-838830daea52" to mapOf("w" to setOf("write")))
        val other = mapOf("aaaa-bbbb" to mapOf("w" to setOf("write")))
        val services = linkedMapOf<String, Map<String, Set<String>>>()
        services.putAll(other)
        services.putAll(niu)
        assertEquals("8ec94e30-f315-4f60-9fb8-838830daea52", NiuGattMatcher.pickService(services))
    }

    @Test
    fun 已知帧总数16条且解析全覆盖() {
        assertEquals(6 + 8 + 2, NiuFrames.knownFrames().size)
        for ((frame, _) in NiuFrames.knownFrames()) {
            assertNotNull(NiuFrameParser.parse(frame))
        }
    }
}
