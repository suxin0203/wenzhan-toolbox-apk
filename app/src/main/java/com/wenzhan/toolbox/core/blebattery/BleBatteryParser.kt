package com.wenzhan.toolbox.core.blebattery

/**
 * 智霸/小哈系电池 BLE 广播名解析（无连接，纯设备名协议）。
 *
 * 协议：设备名 = 电池唯一编号 + "SOC" + 三位电量百分比（000-100，不足补 0）
 * 示例：B300DEMO00000ASOC079 → 编号 B300DEMO00000A，电量 79%
 *
 * 容错约定：
 * - 编号比较大小写不敏感（统一按大写返回，避免用户手输大小写不一致绑定失败）
 * - SOC 必须恰好 3 位数字且数值 0-100，多一位/少一位/非数字一律拒绝
 */
object BleBatteryParser {

    data class Parsed(val code: String, val soc: Int)

    private val SOC_RANGE = 0..100

    /**
     * 判定 [name] 是否为指定编号 [code] 的电池广播，是则返回解析结果。
     * 编号允许出现在品牌前缀之后（如小哈：HBB8903412399SOC098，编号 8903412399），
     * 故按「名字含编号且编号后紧跟 SOC」匹配。
     */
    fun parseBattery(name: String?, code: String): Parsed? {
        if (name.isNullOrBlank() || code.isBlank()) return null
        val n = normalize(name)
        val c = normalize(code)
        val idx = n.indexOf(c)
        if (idx < 0) return null
        val tail = n.substring(idx + c.length)
        if (!tail.startsWith("SOC")) return null
        return tailToParsed(tail.substring(3))?.let { Parsed(c, it) }
    }

    /**
     * 从任意广播名提取电池候选（编号未知时的反向绑定用）。
     * 取最后一个 "SOC" 分隔（编号本身理论上不含 SOC，防御性取末位）。
     */
    fun extractCandidate(name: String?): Parsed? {
        if (name.isNullOrBlank()) return null
        val n = normalize(name)
        val idx = n.lastIndexOf("SOC")
        if (idx <= 0) return null // 没有编号部分或 SOC 开头的裸名，拒绝
        return tailToParsed(n.substring(idx + 3))?.let { Parsed(n.substring(0, idx), it) }
    }

    /**
     * 疑似电池（宽松识别）：名字含 "SOC" 且其后为 1-4 位数字，但未通过严格解析
     * （如位数不对）。用于"其他可能是电池"折叠组的兼容性观察，不代表可读电量。
     */
    fun looksLikeBattery(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val n = normalize(name)
        val idx = n.lastIndexOf("SOC")
        if (idx <= 0) return false
        val tail = n.substring(idx + 3)
        if (tail.isEmpty()) return false
        val digits = tail.takeWhile { it.isDigit() }
        return digits.length in 1..4
    }

    /**
     * 租电款识别（2026-12-09 真机日志实证）：广播名 = 14 位智霸编号（B3 开头）但无 SOC 后缀。
     * 实证样本：租电换电款 B310RENT00000B（AA:BB:CC:00:11:22，广播约35秒后休眠），
     * 对照私售款 B300DEMO00000ASOC042。此类电池电量不在广播里（需 GATT 连接），
     * 作为可绑定电池进主列表（编号=整名），品牌显示按 BleBrandRules 规则表。
     */
    fun looksLikeCodeOnlyBattery(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val n = normalize(name)
        return n.length == 14 && n[0] == 'B' && n[1] == '3' && n[2].isDigit() &&
            n.substring(3).all { it.isDigit() || it in 'A'..'Z' }
    }

    /** 从仅编号广播名提取电池编号（大写返回；不命中返回 null）。soc 恒为 null——广播里没有。 */
    fun extractCodeOnly(name: String?): String? =
        name?.let { n -> if (looksLikeCodeOnlyBattery(n)) normalize(n) else null }

    private fun tailToParsed(tailAfterSoc: String): Int? {
        if (tailAfterSoc.length != 3) return null
        if (!tailAfterSoc.all { it.isDigit() }) return null
        val soc = tailAfterSoc.toInt()
        return if (soc in SOC_RANGE) soc else null
    }

    private fun normalize(s: String): String = s.trim().uppercase()
}
