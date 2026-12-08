package com.wenzhan.toolbox.core.blebattery

/**
 * 换电/租电电池品牌规则表（"配置文件"式适配：新品牌加一行 Rule 即可）。
 *
 * 背景（2026-12-09 真机日志实证）：租电/换电款电池广播名 = 14 位编号、无 SOC 后缀
 * （样本：B310RENT00000B @ AA:BB:CC:00:11:22，智租换电 72V），电量不在广播里、需连接读取。
 * 此类电池统一进"附近的电池"列表可绑定；显示名按本表命中品牌，未命中显示通用"电池"。
 *
 * 品牌启用规则（用户定）：前缀唯一性被证实才给品牌名（如"智租换电"），否则一律"电池+编号"。
 * 候选证据（暂不启用，样本 n=1）：智租换电 B355ZZZ 前缀——与私售款 B358S0Z 同属 B3 家族，
 * 单样本无法区分是品牌前缀还是流水号巧合；再多采几块租电电池样本（日志 SUSP/RENT 行）证实后再加：
 *     Rule(Regex("^B355ZZZ"), "智租换电"),
 */
object BleBrandRules {

    data class Rule(val pattern: Regex, val brand: String)

    /** 已证实的品牌规则（当前为空；加行格式见文件头注释）。 */
    val rules: List<Rule> = listOf()

    /** 仅编号广播的显示品牌：命中规则返回品牌名，未命中返回 null（UI 显示通用"电池"）。 */
    fun brandOfCodeOnly(code: String): String? =
        rules.firstOrNull { it.pattern.containsMatchIn(code) }?.brand
}
