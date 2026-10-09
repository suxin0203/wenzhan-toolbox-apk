package com.wenzhan.toolbox.core.niu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 核心回归测试:全部指令帧 = 教程/助手日志中的数字串按字面 hex(2026-10-01 数制修正)。
 * 历史教训:这些数字串本身就是字节,不做十进制→十六进制转换。
 */
class NiuProtocolTest {

    private fun hx(s: String): ByteArray = HexCodec.fromHex(s)

    // ---- 串口族(设置额定电压,尾 31) ----

    @Test
    fun 串口_48V帧与教程一致() {
        assertArrayEquals(
            hx("67 84 85 59 11 12 44 99 61 25 92 28 23 54 22 79 87 26 48 31"),
            NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V48),
        )
    }

    @Test
    fun 串口_60V帧与教程一致() {
        val expected = hx("67 84 85 59 11 12 44 99 61 25 92 28 23 54 22 79 87 26 60 31")
        val actual = NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V60)
        assertArrayEquals(expected, actual)
    }

    @Test
    fun 串口_72V帧与教程一致() {
        assertArrayEquals(
            hx("67 84 85 59 11 12 44 99 61 25 92 28 23 54 22 79 87 26 72 31"),
            NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V72),
        )
    }

    // ---- 485 族(配置电压+容量码,尾 26) ----

    @Test
    fun 配置485帧_48V默认26Ah_与教程一致() {
        assertArrayEquals(
            hx("67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 02 03 26"),
            NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V48),
        )
    }

    @Test
    fun 配置485帧_60V默认26Ah_与教程一致() {
        assertArrayEquals(
            hx("67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 03 03 26"),
            NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V60),
        )
    }

    @Test
    fun 配置485帧_72V默认26Ah_与教程一致() {
        assertArrayEquals(
            hx("67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 05 03 26"),
            NiuFrames.buildSetVoltage(NiuProtocolFamily.RS485, VoltageLevel.V72),
        )
    }

    @Test
    fun 泛化485帧_60V加45Ah_与朋友助手实测成功帧一致() {
        // 朋友手机 BLE 助手实车写入成功(2026-09):…87 03 0C 26
        assertArrayEquals(
            hx("67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 03 0C 26"),
            NiuFrames.buildConfig485(VoltageLevel.V60, CurrentCode.A45),
        )
    }

    @Test
    fun 泛化485帧_72V加45Ah_与朋友助手实测成功帧一致() {
        // 助手日志多条:…87 05 0C 26
        assertArrayEquals(
            hx("67 84 85 59 11 12 76 99 61 22 92 43 23 54 45 39 87 05 0C 26"),
            NiuFrames.buildConfig485(VoltageLevel.V72, CurrentCode.A45),
        )
    }

    @Test
    fun 电流码对照表_与教程一致() {
        // 26安=03,35安=08,38安=06,45安=0C,48安=07(查表值,非算术)
        assertEquals(0x03, CurrentCode.fromAh(26)!!.code)
        assertEquals(0x08, CurrentCode.fromAh(35)!!.code)
        assertEquals(0x06, CurrentCode.fromAh(38)!!.code)
        assertEquals(0x0C, CurrentCode.fromAh(45)!!.code)
        assertEquals(0x07, CurrentCode.fromAh(48)!!.code)
        assertNull(CurrentCode.fromAh(20))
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
        assertNull(NiuFrames.buildHandshake(NiuProtocolFamily.UART_SINGLE_WIRE))
        assertNull(NiuFrames.buildHandshake(NiuProtocolFamily.RS485))
    }

    @Test
    fun 解析器识别全部6条电压帧() {
        for (family in NiuProtocolFamily.entries) {
            for (level in VoltageLevel.entries) {
                val r = NiuFrameParser.parse(NiuFrames.buildSetVoltage(family, level))
                // 485 帧解析带出默认电流码 26Ah
                val cur = if (family == NiuProtocolFamily.RS485) CurrentCode.A26 else null
                assertEquals(NiuFrameParser.Result.VoltageFrame(family, level, cur), r)
            }
        }
    }

    @Test
    fun 解析器容错识别表外电流码() {
        // 72V + 表外电流码 0x0D:头/尾匹配即应识别为 485·72V(电流码未知标 null)
        val frame = NiuFrames.buildConfig485(VoltageLevel.V72, CurrentCode.A45).copyOf()
        frame[18] = 0x0D
        val r = NiuFrameParser.parse(frame)
        assertEquals(NiuFrameParser.Result.VoltageFrame(NiuProtocolFamily.RS485, VoltageLevel.V72, null), r)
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
        assertEquals(
            "串口·设置60V",
            NiuFrameParser.describe(NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V60)),
        )
        assertEquals(
            "485·配置60V/45Ah",
            NiuFrameParser.describe(NiuFrames.buildConfig485(VoltageLevel.V60, CurrentCode.A45)),
        )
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
