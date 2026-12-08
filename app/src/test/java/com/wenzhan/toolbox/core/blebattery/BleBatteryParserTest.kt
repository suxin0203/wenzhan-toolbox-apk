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

    // ===== looksLikeCodeOnlyBattery：租电款（2026-12-09 真机日志实证格式）=====

    @Test
    fun codeOnly_rentalSample_matches() {
        // 真机实证样本：租电换电款 B310RENT00000B（AA:BB:CC:00:11:22，无 SOC 后缀）
        assertTrue(BleBatteryParser.looksLikeCodeOnlyBattery("B310RENT00000B"))
        assertTrue(BleBatteryParser.looksLikeCodeOnlyBattery("b310rent00000b")) // 大小写不敏感
        // 私售款协议总是带 SOC 后缀，裸 14 位编号只会是租电款固件 → 同样命中
        assertTrue(BleBatteryParser.looksLikeCodeOnlyBattery("B300DEMO00000A"))
        // 私售款完整名（17 位）→ 不是"仅编号"，走严格解析路径
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery("B300DEMO00000ASOC042"))
    }

    @Test
    fun codeOnly_otherDevices_rejected() {
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery("CAS6C3E2R8SF012371")) // 17 位
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery("G6DAVGB"))            // 7 位
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery("U-GWH2FDD"))          // 含连字符
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery("AIMA-528C4C"))
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery(null))
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery(""))
        assertFalse(BleBatteryParser.looksLikeCodeOnlyBattery("B3ZZZZXIC05D11"))     // B3 后非数字
    }

    // ===== extractCodeOnly：租电款编号提取（进绑定列表用）=====

    @Test
    fun codeOnlyExtract_rentalSample() {
        assertEquals("B310RENT00000B", BleBatteryParser.extractCodeOnly("B310RENT00000B"))
        assertEquals("B310RENT00000B", BleBatteryParser.extractCodeOnly("b310rent00000b"))
    }

    @Test
    fun codeOnlyExtract_nonMatches() {
        assertNull(BleBatteryParser.extractCodeOnly("B300DEMO00000ASOC042")) // 私售款走严格解析
        assertNull(BleBatteryParser.extractCodeOnly("U-GWH2FDD"))
        assertNull(BleBatteryParser.extractCodeOnly(null))
    }

    // ===== BleBrandRules：品牌规则表 =====

    @Test
    fun brandRules_noConfirmedRules_returnsNull() {
        // 智租前缀唯一性未证实（样本 n=1），规则表为空 → UI 兜底显示通用"电池+编号"
        assertNull(com.wenzhan.toolbox.core.blebattery.BleBrandRules.brandOfCodeOnly("B310RENT00000B"))
    }
}
