package com.wenzhan.toolbox.core.blebattery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 电池广播名解析：编号+SOC+三位电量（协议见 BleBatteryParser 注释）。 */
class BleBatteryParserTest {

    // ===== parseBattery：按编号匹配 =====

    @Test
    fun parse_alphanumericCode() {
        val r = BleBatteryParser.parseBattery("B300DEMO00000ASOC079", "B300DEMO00000A")
        assertEquals("B300DEMO00000A", r!!.code)
        assertEquals(79, r.soc)
    }

    @Test
    fun parse_numericCode_xiaoha() {
        val r = BleBatteryParser.parseBattery("HBB8903412399SOC098", "8903412399")
        assertEquals("8903412399", r!!.code)
        assertEquals(98, r.soc)
    }

    @Test
    fun parse_lowercaseInput_normalized() {
        val r = BleBatteryParser.parseBattery("b300demo00000asoc079", "b300demo00000a")
        assertEquals("B300DEMO00000A", r!!.code)
        assertEquals(79, r.soc)
    }

    @Test
    fun parse_boundCodeCaseInsensitive() {
        // 用户手输小写编号，广播大写
        val r = BleBatteryParser.parseBattery("B300DEMO00000ASOC079", "b300demo00000a")
        assertEquals(79, r!!.soc)
    }

    @Test
    fun parse_socZero_and_hundred() {
        assertEquals(0, BleBatteryParser.parseBattery("ABC123SOC000", "ABC123")!!.soc)
        assertEquals(100, BleBatteryParser.parseBattery("ABC123SOC100", "ABC123")!!.soc)
    }

    @Test
    fun parse_wrongCode_returnsNull() {
        assertNull(BleBatteryParser.parseBattery("B300DEMO00000ASOC079", "OTHER123"))
    }

    @Test
    fun parse_rejectsMalformedSoc() {
        assertNull(BleBatteryParser.parseBattery("ABC123SOC79", "ABC123"))   // 两位
        assertNull(BleBatteryParser.parseBattery("ABC123SOC0790", "ABC123")) // 四位
        assertNull(BleBatteryParser.parseBattery("ABC123SOC07A", "ABC123"))  // 非数字
        assertNull(BleBatteryParser.parseBattery("ABC123SOC101", "ABC123"))  // 超范围
    }

    @Test
    fun parse_rejectsNoSoc_and_nullBlank() {
        assertNull(BleBatteryParser.parseBattery("ABC123", "ABC123"))
        assertNull(BleBatteryParser.parseBattery(null, "ABC123"))
        assertNull(BleBatteryParser.parseBattery("", "ABC123"))
        assertNull(BleBatteryParser.parseBattery("ABC123SOC079", ""))
    }

    // ===== extractCandidate：编号未知时的候选识别 =====

    @Test
    fun candidate_extractsCodeAndSoc() {
        val r = BleBatteryParser.extractCandidate("B300DEMO00000ASOC079")
        assertEquals("B300DEMO00000A", r!!.code)
        assertEquals(79, r.soc)
    }

    @Test
    fun candidate_numericCode() {
        val r = BleBatteryParser.extractCandidate("HBB8903412399SOC001")
        assertEquals("HBB8903412399", r!!.code)
        assertEquals(1, r.soc)
    }

    @Test
    fun candidate_rejectsNonBatteryNames() {
        // 周边普通设备名（小米/华为耳机等典型样式）不能误报为电池
        assertNull(BleBatteryParser.extractCandidate("Xiaomi 14"))
        assertNull(BleBatteryParser.extractCandidate("FreeBuds Pro"))
        assertNull(BleBatteryParser.extractCandidate("MI Band 8"))
        assertNull(BleBatteryParser.extractCandidate("SOC079"))        // 裸 SOC 无编号
        assertNull(BleBatteryParser.extractCandidate(null))
        assertNull(BleBatteryParser.extractCandidate(""))
    }

    @Test
    fun candidate_rejectsBadSocTail() {
        assertNull(BleBatteryParser.extractCandidate("ABC123SOC79"))     // 两位
        assertNull(BleBatteryParser.extractCandidate("ABC123SOC0799"))   // 四位
    }

    // ===== looksLikeBattery：宽松疑似识别（其他可能是电池折叠组）=====

    @Test
    fun loose_socWithWrongDigits_isSuspect() {
        assertTrue(BleBatteryParser.looksLikeBattery("ABC123SOC79"))    // 两位
        assertTrue(BleBatteryParser.looksLikeBattery("ABC123SOC0790")) // 四位
    }

    @Test
    fun loose_validBattery_alsoMatches_uiExcludesByStrictParse() {
        // 宽松识别对合法名同样返回 true；"排除严格可解析"由 UI 层 extractCandidate 完成
        assertTrue(BleBatteryParser.looksLikeBattery("ABC123SOC079"))
    }

    @Test
    fun loose_nonBatteryNames_rejected() {
        assertFalse(BleBatteryParser.looksLikeBattery("Xiaomi 14"))
        assertFalse(BleBatteryParser.looksLikeBattery("FreeBuds Pro"))
        assertFalse(BleBatteryParser.looksLikeBattery("SOC079"))   // 无编号部分
        assertFalse(BleBatteryParser.looksLikeBattery(null))
        assertFalse(BleBatteryParser.looksLikeBattery("ABC123SOC")) // SOC 后无数字
    }
}
