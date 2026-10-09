package com.wenzhan.toolbox.core.niu

/**
 * 小牛控制器调压协议层(纯 Kotlin,无 Android 依赖)。
 *
 * 帧格式来源:视频素材截图逐字节抄录(十进制转十六进制),两族帧均为 20 字节、
 * 完全固定、无校验计算,仅在对应位置替换电压字节/档位索引。
 * 详见 Desktop\文栈工具箱\ble-apk-analysis\小牛调压APP分析报告.md。
 */

/** 电压档位。 */
enum class VoltageLevel(
    val volts: Int,
    /** 串口帧电压字节:BCD 编码(48V→0x48,60V→0x60,72V→0x72)。 */
    val uartByte: Int,
    /** 485 帧倒数第 3 字节的档位索引。 */
    val rs485Index: Int,
) {
    V48(48, 0x48, 0x02),
    V60(60, 0x60, 0x03),
    V72(72, 0x72, 0x05);

    companion object {
        fun fromVolts(volts: Int): VoltageLevel = entries.first { it.volts == volts }
    }
}

/** 控制器协议族:串口车型(新款主流)/ 485 车型(经典原厂)。 */
enum class NiuProtocolFamily(val label: String) {
    UART_SINGLE_WIRE("串口"),
    RS485("485");
}

/** ByteArray 与十六进制字符串互转。 */
object HexCodec {

    private val HEX_DIGITS = "0123456789ABCDEF".toCharArray()

    /** 字节转十六进制串,默认空格分隔:[0x43,0x54] -> "43 54"。 */
    fun toHex(bytes: ByteArray, separator: String = " "): String =
        bytes.joinToString(separator) { b ->
            val v = b.toInt() and 0xFF
            "${HEX_DIGITS[v ushr 4]}${HEX_DIGITS[v and 0x0F]}"
        }

    /**
     * 十六进制串转字节。容忍空格/冒号/大小写,奇数长度自动前补 0
     * (与参考 APP 行为一致,便于手动输入)。含非法字符时抛 [IllegalArgumentException]。
     */
    fun fromHex(hex: String): ByteArray {
        val cleaned = normalize(hex)
        val out = ByteArray(cleaned.length / 2)
        for (i in out.indices) {
            out[i] = ((Character.digit(cleaned[i * 2], 16) shl 4) or Character.digit(cleaned[i * 2 + 1], 16)).toByte()
        }
        return out
    }

    /** 清理并规范用户输入:去空格/冒号、转大写、奇数长度前补 0。非法字符抛异常。 */
    fun normalize(hex: String): String {
        val cleaned = hex.replace(" ", "").replace(":", "").uppercase()
        require(cleaned.isNotEmpty()) { "输入为空" }
        require(cleaned.all { it in '0'..'9' || it in 'A'..'F' }) { "含非法十六进制字符: \"$hex\"" }
        return if (cleaned.length % 2 == 1) "0$cleaned" else cleaned
    }
}

/** 电池电流规格(485 配置帧倒数第 2 字节)。代码为控制器查表值,非算术关系,来源=教程第7图。 */
enum class CurrentCode(val ah: Int, val code: Int) {
    A26(26, 0x03),
    A35(35, 0x08),
    A38(38, 0x06),
    A45(45, 0x0C),
    A48(48, 0x07);

    companion object {
        fun fromAh(ah: Int): CurrentCode? = entries.firstOrNull { it.ah == ah }
    }
}

/** 容量配置档(485 帧族,功能码 38 86)。数值按 BCD 编码:39.5Ah→0x39,0x50;23Ah→0x23,0x00。 */
enum class CapacityLevel(val label: String, val intPart: Int, val fracPart: Int) {
    AH39_5("39.5Ah", 39, 50),
    AH23("23Ah", 23, 0);
}

/**
 * 串口(一线通)帧族的其他功能指令(限速/仪表/报警),来源=教程第1图,数字串即 hex 字节(2026-10-01 数制修正)。
 * 均为固定帧,与"设置额定电压"共用帧头结构,仅参数字节不同。
 */
enum class ExtraCommand(val label: String, val frame: ByteArray) {
    UNLOCK_SPEED_ALARM(
        "解限速和报警音",
        HexCodec.fromHex("6784855911124499612592282354227987263531"),
    ),
    LIMIT_SPEED_ALARM_ON(
        "限速并开超速报警",
        // 独立帧,不与其他共头部
        HexCodec.fromHex("6784568726353113346130602277419687263531"),
    ),
    DASH_25_REMOVE(
        "解除仪表25码上限",
        HexCodec.fromHex("6784855911124499612592282354227984263531"),
    ),
    DASH_25_RESTORE(
        "恢复仪表25码上限",
        HexCodec.fromHex("6784855911124499612592282354227984253531"),
    ),
    ALARM_ONLY_OFF(
        "单独解报警音",
        HexCodec.fromHex("6784855911124499612592282354227986293531"),
    ),
    SPEED_ONLY_UNLOCK(
        "单独解限速",
        HexCodec.fromHex("6784855911124499612592282354227986283531"),
    ),
    X3_UNLOCK_SPEED(
        "X3车型解限速",
        HexCodec.fromHex("6784855922124433616292282354227987263531"),
    ),
    X3_LIMIT_SPEED(
        "X3车型限速",
        HexCodec.fromHex("6784855922124433616292282354227987273531"),
    );

    companion object {
        fun fromLabel(label: String): ExtraCommand? = entries.firstOrNull { it.label == label }
    }
}

/**
 * 小牛车机蓝牙名识别。
 * 真实广播名形如 "NIU Link 82D6"、"NIU Link+ E230"(末尾 4 位随车不同),
 * 旧模块也有 "NIU-xxx" 形态;识别规则以 NIU 为关键词,不做精确全名匹配。
 */
object NiuDeviceFilter {

    /** 名称规范化后以 NIU 开头,或包含 "NIU LINK",即视为小牛车机。 */
    fun isNiuVehicle(name: String?): Boolean {
        val n = name?.trim()?.uppercase() ?: return false
        return n.startsWith("NIU") || n.contains("NIU LINK")
    }
}

/** 调压指令帧构造。 */
object NiuFrames {

    /** 单线串口帧前 18 字节(所有电压档共用)。 */
    private val UART_HEAD: ByteArray =
        HexCodec.fromHex("678485591112449961259228235422798726")
    private const val UART_TAIL: Int = 0x31

    /** 485 帧前 17 字节;其后为 电压码 + 电流码 + 固定尾字节。 */
    internal val RS485_HEAD: ByteArray =
        HexCodec.fromHex("6784855911127699612292432354453987")
    internal const val RS485_TAIL: Int = 0x26

    /** 容量配置帧前 17 字节(功能码 26 56 与电压配置的 27 57 区分)。 */
    private val CAPACITY_HEAD: ByteArray =
        HexCodec.fromHex("6784855911127699612292432354453886")

    /** 构造"设置额定电压"指令帧(20 字节)。 */
    fun buildSetVoltage(family: NiuProtocolFamily, level: VoltageLevel): ByteArray =
        when (family) {
            NiuProtocolFamily.UART_SINGLE_WIRE ->
                UART_HEAD + byteArrayOf(level.uartByte.toByte(), UART_TAIL.toByte())
            NiuProtocolFamily.RS485 -> buildConfig485(level, CurrentCode.A26)
        }

    /**
     * 485 配置帧泛化:倒数第 3 字节=电压码、倒数第 2 字节=电流码(按电池规格选),
     * 教程原话"按照你电池的规格改动倒数第三、第二的数字"。
     * [buildSetVoltage] 的 485 分支等价于本函数 + 默认 26Ah(与视频素材帧一致)。
     */
    fun buildConfig485(level: VoltageLevel, current: CurrentCode): ByteArray =
        RS485_HEAD + byteArrayOf(level.rs485Index.toByte(), current.code.toByte(), RS485_TAIL.toByte())

    /** 容量配置帧(485 帧族):头 + 容量 BCD 两字节(整数,小数)+ 尾。39.5Ah→39 50。 */
    fun buildCapacity(cap: CapacityLevel): ByteArray {
        fun bcd(n: Int): Int = ((n / 10) shl 4) or (n % 10)
        return CAPACITY_HEAD + byteArrayOf(
            bcd(cap.intPart).toByte(),
            bcd(cap.fracPart).toByte(),
            RS485_TAIL.toByte(),
        )
    }

    /** 串口(一线通)其他功能指令帧(固定 20 字节)。 */
    fun buildExtra(cmd: ExtraCommand): ByteArray = cmd.frame

    /** 全部已知帧 → 解析结果注册表(解析器与日志描述共用)。485 条目携带默认电流码 26Ah。 */
    internal fun knownFrames(): List<Pair<ByteArray, NiuFrameParser.Result>> = buildList {
        for (v in VoltageLevel.entries) {
            add(buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, v) to
                NiuFrameParser.Result.VoltageFrame(NiuProtocolFamily.UART_SINGLE_WIRE, v, null))
        }
        for (v in VoltageLevel.entries) {
            add(buildConfig485(v, CurrentCode.A26) to
                NiuFrameParser.Result.VoltageFrame(NiuProtocolFamily.RS485, v, CurrentCode.A26))
        }
        for (c in ExtraCommand.entries) {
            add(buildExtra(c) to NiuFrameParser.Result.Extra(c))
        }
        for (cap in CapacityLevel.entries) {
            add(buildCapacity(cap) to NiuFrameParser.Result.Capacity(cap))
        }
    }

    /**
     * 握手/唤醒帧:视频素材只截取到电压设置帧,握手帧留空待补,不编造。
     * 拿到真实帧后把十六进制串填进 [HANDSHAKE_HEX] 即自动生效。
     */
    private val HANDSHAKE_HEX: Map<NiuProtocolFamily, String> = mapOf(
        NiuProtocolFamily.UART_SINGLE_WIRE to "",
        NiuProtocolFamily.RS485 to "",
    )

    /** 握手帧未配置时返回 null,调用方应跳过握手步骤。 */
    fun buildHandshake(family: NiuProtocolFamily): ByteArray? =
        HANDSHAKE_HEX[family]?.takeIf { it.isNotBlank() }?.let { HexCodec.fromHex(it) }
}

/** 识别收/发帧内容,用于日志展示与模拟车机的响应判断。 */
object NiuFrameParser {

    sealed interface Result {
        data class VoltageFrame(
            val family: NiuProtocolFamily,
            val level: VoltageLevel,
            /** 485 配置帧的电流规格;串口帧为 null。 */
            val current: CurrentCode? = null,
        ) : Result
        data class Extra(val command: ExtraCommand) : Result
        data class Capacity(val cap: CapacityLevel) : Result
    }

    private val registry: List<Pair<ByteArray, Result>> by lazy { NiuFrames.knownFrames() }

    /**
     * 与全部已知帧(6 调压 + 8 其他功能 + 2 容量)做精确匹配。
     * 另对 485 配置帧做容错解析:头/尾匹配即解析,电压码或电流码超出已知表也能识别(标 null)。
     */
    fun parse(frame: ByteArray): Result? {
        if (frame.size != 20) return null
        registry.firstOrNull { it.first.contentEquals(frame) }?.let { return it.second }
        // 容错:485 配置帧(头部 17 字节 + 尾 1A),电压码/电流码可能是表外值
        if (frame.copyOfRange(0, 17).contentEquals(NiuFrames.RS485_HEAD) &&
            frame[19] == NiuFrames.RS485_TAIL.toByte()
        ) {
            val level = VoltageLevel.entries.firstOrNull { it.rs485Index == (frame[17].toInt() and 0xFF) }
            val cur = CurrentCode.entries.firstOrNull { it.code == (frame[18].toInt() and 0xFF) }
            if (level != null) return Result.VoltageFrame(NiuProtocolFamily.RS485, level, cur)
        }
        return null
    }

    /** 人类可读的帧描述,如"串口·设置60V"、"485·配置60V/45Ah"。 */
    fun describe(frame: ByteArray): String {
        if (frame.size != 20) return "未知帧(${HexCodec.toHex(frame)})"
        return when (val r = parse(frame)) {
            is Result.VoltageFrame ->
                if (r.family == NiuProtocolFamily.RS485) {
                    val cur = r.current?.let { "${it.ah}Ah" }
                        ?: "码0x${(frame[18].toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')}"
                    "485·配置${r.level.volts}V/$cur"
                } else {
                    "串口·设置${r.level.volts}V"
                }
            is Result.Extra -> "串口·${r.command.label}"
            is Result.Capacity -> "485·配置容量${r.cap.label}"
            null -> "未知帧(${HexCodec.toHex(frame)})"
        }
    }
}
