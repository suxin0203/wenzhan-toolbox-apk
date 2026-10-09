package com.wenzhan.toolbox.core.niu

/**
 * 小牛车型 → 协议族对照表(用户提供,2026-09;以车机实际通信为准)。
 *
 * 热门车型在页面直接展示,[ALL] 中其余车型折叠在"展开全部车型"里。
 */
data class NiuModel(val label: String, val family: NiuProtocolFamily, val popular: Boolean = false)

object NiuModels {

    val ALL: List<NiuModel> = listOf(
        // ---- 串口协议 · 热门(新款主流) ----
        // 注意:NX风速 (2026) 已于 2026-09-23 真车实测归入 485(见下方 RS485 段),勿再移回串口。
        NiuModel("FX风速 (2025)", NiuProtocolFamily.UART_SINGLE_WIRE, popular = true),
        NiuModel("NX马拉松 (2025)", NiuProtocolFamily.UART_SINGLE_WIRE, popular = true),
        NiuModel("MT Sport (2025/2026)", NiuProtocolFamily.UART_SINGLE_WIRE, popular = true),
        NiuModel("NXT2 (2026)", NiuProtocolFamily.UART_SINGLE_WIRE, popular = true),
        NiuModel("U1E", NiuProtocolFamily.UART_SINGLE_WIRE, popular = true),
        NiuModel("K ONE", NiuProtocolFamily.UART_SINGLE_WIRE, popular = true),
        // ---- 串口协议 · 完整列表 ----
        NiuModel("NL (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("NAT citi (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("NST Sport (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("FXT 铝酸版 (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("FXT ABS版 (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("FS CITI (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("NXT2 OCTI (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("NXT2 OSPORT (2025)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("FXT 铝酸版 (2024)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("MT 铝酸版 (2024)", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("G400", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("F400", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("U ONE", NiuProtocolFamily.UART_SINGLE_WIRE),
        NiuModel("NX 马拉松", NiuProtocolFamily.UART_SINGLE_WIRE),
        // ---- 485 协议 · 热门(经典主流) ----
        // NX风速 (2026):2026-09-23 真车实测,485 配置帧(60V/72V·45Ah)经 8ec94e32 写入有效 → 归 485。
        NiuModel("NX风速 (2026)", NiuProtocolFamily.RS485, popular = true),
        NiuModel("NQi GT", NiuProtocolFamily.RS485, popular = true),
        NiuModel("MQiL", NiuProtocolFamily.RS485, popular = true),
        NiuModel("老款 N1S", NiuProtocolFamily.RS485, popular = true),
        NiuModel("U系经典款", NiuProtocolFamily.RS485, popular = true),
        NiuModel("MQi+", NiuProtocolFamily.RS485, popular = true),
        // ---- 485 协议 · 完整列表 ----
        NiuModel("老款 N1", NiuProtocolFamily.RS485),
        NiuModel("N1S", NiuProtocolFamily.RS485),
        NiuModel("老 NQi (睿世版)", NiuProtocolFamily.RS485),
        NiuModel("老 NQi (博世电机版)", NiuProtocolFamily.RS485),
        NiuModel("新 NQi (2022)", NiuProtocolFamily.RS485),
        NiuModel("NQi GT (V极电机版)", NiuProtocolFamily.RS485),
        NiuModel("M1", NiuProtocolFamily.RS485),
        NiuModel("MQi", NiuProtocolFamily.RS485),
        NiuModel("M+", NiuProtocolFamily.RS485),
        NiuModel("MQi+s", NiuProtocolFamily.RS485),
        NiuModel("MS", NiuProtocolFamily.RS485),
        NiuModel("M2", NiuProtocolFamily.RS485),
        NiuModel("MQi2s", NiuProtocolFamily.RS485),
        NiuModel("MQi GT EVO", NiuProtocolFamily.RS485),
        NiuModel("U系车型", NiuProtocolFamily.RS485),
    )

    /** 热门车型(页面直接展示)。 */
    fun popular(family: NiuProtocolFamily): List<NiuModel> =
        ALL.filter { it.family == family && it.popular }

    /** 全部车型(展开后展示)。 */
    fun all(family: NiuProtocolFamily): List<NiuModel> =
        ALL.filter { it.family == family }

    /** 按名称查车型(页面记忆选中用)。 */
    fun byLabel(label: String): NiuModel? = ALL.firstOrNull { it.label == label }
}
