package com.wenzhan.toolbox.core.niu

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.util.UUID

/** 车机蓝牙连接状态(与参考 APP 的 ConnectionState 对应,已简化)。 */
enum class BleConnState {
    DISCONNECTED, CONNECTING, CONNECTED, SERVICE_DISCOVERED, DISCONNECTING
}

/** 扫描发现的 BLE 设备。 */
data class BleDevice(val address: String, val name: String?, val rssi: Int = -60)

/** 连接过程事件(错误/断开),页面用于提示。 */
sealed interface BleEvent {
    data class Error(val message: String) : BleEvent
    data object Disconnected : BleEvent
}

/**
 * 车机蓝牙 GATT UUID。
 *
 * 真实结构来自教程实机截图(NIU Link 82D6):服务 8ec94e30 下有两个特征——
 * 回包订阅 8ec94e31(NOTIFY,READ)、指令写入 8ec94e32(WRITE/WRITE_NO_RESPONSE),收发分离。
 *
 * ⚠ 注意:尾段随设备变化(教程样机 …daea51/31/32,用户的 NX 风速为 …daea52),
 * 因此不能对完整 UUID 做精确相等匹配,真机发现服务时须用 [NiuGattMatcher]
 * 按"基型前缀 + 特征属性(NOTIFY/WRITE)"识别。
 */
object NiuUuids {
    /** 教程样机的具体值,仅作识别提示与日志展示。 */
    val SERVICE: UUID = UUID.fromString("8ec94e30-f315-4f60-9fb8-838830daea51")
    val NOTIFY_CHAR: UUID = UUID.fromString("8ec94e31-f315-4f60-9fb8-838830daea51")
    val WRITE_CHAR: UUID = UUID.fromString("8ec94e32-f315-4f60-9fb8-838830daea51")

    /** 旧参考 APP 的默认值;部分模块可能仍是 FF00/FF01,真机接入时作为候选回退。 */
    val LEGACY_SERVICE: UUID = UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb")
    val LEGACY_WRITE_CHAR: UUID = UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")
}

/**
 * 真机 GATT 结构识别(里程碑2用,纯逻辑可测试)。
 *
 * 识别规则(已验证):
 *  - 参考 APP 逆向结论:它不做自动识别,服务发现后列树让用户手选,再按 MAC 存
 *    LastWriteCharacteristic 表下次复用;真正判定"可上传"的是 BLE 标准特征属性位
 *    (WRITE=0x8 / WRITE_NO_RESPONSE=0x4 可写,NOTIFY=0x10 可订阅),设备自身广播,
 *    与 UUID 尾段无关(easyble-x 库内部同样是 getProperties() & mask 判断)。
 *  - 教程实机(NIU Link 82D6)服务基型 8ec94e??-f315-4f60-9fb8-838830daea??;
 *    用户 NX 风速实机尾段不同(…52 而非 …51),故只能匹配基型,不能精确全串。
 *
 * 规则:
 *  1. 服务:UUID 基型命中优先;回退为"含可写特征的首个服务"。
 *  2. 回包特征:属性含 NOTIFY 的那个(实机列第 1 个)。
 *  3. 写入特征:属性含 WRITE 或 WRITE_NO_RESPONSE 的那个(实机列第 2 个)。
 *  4. 首次成功后应按 MAC 固化选择(沿用参考 APP 的 LastWrite 思路),避免每次探测。
 */
object NiuGattMatcher {
    /** 车机服务 UUID 基型(忽略尾段)。 */
    const val SERVICE_BASE_PREFIX = "8ec94e"
    const val SERVICE_BASE_MIDDLE = "-f315-4f60-9fb8-838830daea"

    fun isNiuService(serviceUuid: String): Boolean {
        val u = serviceUuid.lowercase()
        return u.startsWith(SERVICE_BASE_PREFIX) && u.contains(SERVICE_BASE_MIDDLE)
    }

    private val STANDARD_SERVICE_PREFIXES = setOf("00001800", "00001801") // Generic Access / GATT

    /** 从候选服务里挑出车机服务:基型命中优先,否则回退到"非标准服务且含可写特征"的首个候选。 */
    fun pickService(services: Map<String, Map<String, Set<String>>>): String? {
        services.keys.firstOrNull { isNiuService(it) }?.let { return it }
        return services.entries.firstOrNull { (uuid, chars) ->
            uuid.lowercase().take(8) !in STANDARD_SERVICE_PREFIXES &&
                chars.values.any { props -> props.any { it == "write" || it == "write_no_response" } }
        }?.key
    }

    /** 挑回包特征:属性含 notify。 */
    fun pickNotify(chars: Map<String, Set<String>>): String? =
        chars.entries.firstOrNull { (_, props) -> props.any { it == "notify" } }?.key

    /** 挑写入特征:属性含 write / write_no_response。 */
    fun pickWrite(chars: Map<String, Set<String>>): String? =
        chars.entries.firstOrNull { (_, props) ->
            props.any { it == "write" || it == "write_no_response" }
        }?.key
}

/**
 * 蓝牙客户端抽象:UI 只依赖此接口。
 * 两个实现:[MockBleClient](演示模式,模拟车机)与
 * [RealBleClient](真实模式,Android 原生 BLE,见 RealBleClient.kt)。
 */
interface BleClient {
    val state: StateFlow<BleConnState>

    /** 车机回包(notify 数据)。 */
    val incoming: SharedFlow<ByteArray>

    /** 连接过程事件。 */
    val events: SharedFlow<BleEvent>

    /**
     * 持续扫描并按名称前缀过滤;前缀为空/null 时不过滤。
     * 冷流:收集即开始扫描,取消收集即停止。
     */
    fun scan(namePrefix: String?): Flow<BleDevice>

    /** 挂起直到 SERVICE_DISCOVERED(成功)或失败返回 false。 */
    suspend fun connect(device: BleDevice): Boolean

    suspend fun disconnect()

    /** 向写特征发送指令帧。 */
    suspend fun write(data: ByteArray): Result<Unit>
}
