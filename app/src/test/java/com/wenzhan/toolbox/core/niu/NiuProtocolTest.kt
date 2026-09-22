package com.wenzhan.toolbox.core.niu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 核心回归测试:6 条指令帧与视频素材截图逐字节一致(十进制转十六进制)。
 * 这是把逆向成果钉死的测试,帧模板任何变动都会在这里先红。
 */
class NiuProtocolTest {

    private fun dec(dec: List<Int>): ByteArray =
        dec.map { it.toByte() }.toByteArray()

    @Test
    fun 单线串口_48V帧与视频素材一致() {
        // 截图原文(十进制): 67 84 85 59 11 12 44 99 61 25 92 28 23 54 22 79 87 26 48 31
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 87, 26, 48, 31))
        assertArrayEquals(
            expected,
            NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V48),
        )
    }

    @Test
    fun 单线串口_60V帧与视频素材一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 87, 26, 60, 31))
        assertArrayEquals(
            expected,
            NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V60),
        )
    }

    @Test
    fun 单线串口_72V帧与视频素材一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 44, 99, 61, 25, 92, 28, 23, 54, 22, 79, 87, 26, 72, 31))
        assertArrayEquals(
            expected,
            NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V72),
        )
    }

    @Test
    fun RS485_48V帧与视频素材一致() {
        // 截图原文(十进制): 67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 02 03 26
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 39, 87, 2, 3, 26))
        assertArrayEquals(expected, NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V48))
    }

    @Test
    fun RS485_60V帧与视频素材一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 39, 87, 3, 3, 26))
        assertArrayEquals(expected, NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V60))
    }

    @Test
    fun RS485_72V帧与视频素材一致() {
        val expected = dec(listOf(67, 84, 85, 59, 11, 12, 76, 99, 61, 22, 92, 43, 23, 54, 45, 39, 87, 5, 3, 26))
        assertArrayEquals(expected, NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V72))
    }

    @Test
    fun 帧长恒为20字节() {
        for (family in NiuProtocolFamily.entries) {
            for (level in VoltageLevel.entries) {
                assertEquals(20, NiuFrames.buildSetVoltage(family, level).size)
            }
        }
    }

    @Test
    fun 握手帧未配置时返回null() {
        // 视频素材未截取到握手帧,占位不编造
        assertNull(NiuFrames.buildHandshake(NiuProtocolFamily.UART_SINGLE_WIRE))
        assertNull(NiuFrames.buildHandshake(NiuProtocolFamily.RS485))
    }

    @Test
    fun 解析器识别全部6条电压帧() {
        for (family in NiuProtocolFamily.entries) {
            for (level in VoltageLevel.entries) {
                val r = NiuFrameParser.parse(NiuFrames.buildSetVoltage(family, level))
                assertEquals(NiuFrameParser.Result.VoltageFrame(family, level), r)
            }
        }
    }

    @Test
    fun 解析器拒绝非法帧() {
        assertNull(NiuFrameParser.parse(ByteArray(19)))
        val frame = NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V48).copyOf()
        frame[0] = 0x00
        assertNull(NiuFrameParser.parse(frame))
    }

    @Test
    fun describe_输出可读描述() {
        val frame = NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V60)
        assertEquals("单线串口·设置60V", NiuFrameParser.describe(frame))
    }

    @Test
    fun HexCodec_往返与容错() {
        assertEquals("43 54 55", HexCodec.toHex(byteArrayOf(0x43, 0x54, 0x55)))
        assertArrayEquals(byteArrayOf(0xAB.toByte(), 0x0C), HexCodec.fromHex("AB 0C"))
        assertArrayEquals(byteArrayOf(0xAB.toByte(), 0x0C), HexCodec.fromHex("ab:0c"))
        val bytes = NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V72)
        assertArrayEquals(bytes, HexCodec.fromHex(HexCodec.toHex(bytes)))
    }

    @Test
    fun HexCodec_奇数长度自动前补0() {
        // 参考APP行为:手动输入奇数位自动前补0("ABC" -> "0ABC")
        assertArrayEquals(byteArrayOf(0x0A, 0xBC.toByte()), HexCodec.fromHex("ABC"))
        assertEquals("0A BC", HexCodec.toHex(HexCodec.fromHex("abc")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun HexCodec_非法字符拒绝() {
        HexCodec.fromHex("GG")
    }

    @Test
    fun HexCodec_normalize_规范输出() {
        assertEquals("435455", HexCodec.normalize("43 54:55"))
        assertEquals("0ABC", HexCodec.normalize("abc"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun HexCodec_normalize_空输入拒绝() {
        HexCodec.normalize("  ")
    }
}
