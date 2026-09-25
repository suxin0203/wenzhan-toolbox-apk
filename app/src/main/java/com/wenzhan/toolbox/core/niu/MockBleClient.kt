package com.wenzhan.toolbox.core.niu

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.io.IOException

/** 模拟车机的行为参数,可注入故障供测试。 */
data class MockScenario(
    /** 周边广播的设备列表:两台小牛 + 干扰设备。MAC 一律用虚构地址段,不收录真实设备地址。 */
    val fakeDevices: List<BleDevice> = listOf(
        BleDevice("02:11:22:33:82:D6", "NIU Link 82D6", -58),
        BleDevice("02:11:22:33:E2:30", "NIU Link+ E230", -88),
        BleDevice("02:11:22:33:30:34", "Mijia Scale S400 3034", -85),
        BleDevice("02:11:22:33:3E:8E", "midea", -82),
    ),
    val scanIntervalMs: Long = 300,
    val connectDelayMs: Long = 400,
    val serviceDiscoverDelayMs: Long = 250,
    val ackDelayMs: Long = 120,
    val disconnectDelayMs: Long = 100,
    val failConnect: Boolean = false,
    val connectFailReason: String = "车机未上电",
    val failWrite: Boolean = false,
) {
    /**
     * 模拟车机 ACK:6 字节协议头 + 功能码 06 + 状态(01 成功 / 00 失败)。
     * 注意:此 ACK 格式为演示模拟值,并非真实车机回包(真实格式待 HCI 抓包确认)。
     */
    fun ack(ok: Boolean): ByteArray =
        byteArrayOf(0x43, 0x54, 0x55, 0x3B, 0x0B, 0x0C, 0x06, if (ok) 0x01 else 0x00)
}

/**
 * 模拟车机蓝牙:无需真实设备即可跑通"扫描→连接→发帧→收ACK"全流程。
 * 行为:
 *  - 扫描:按间隔持续广播一台假车机,支持名称前缀过滤
 *  - 连接:CONNECTING → CONNECTED → SERVICE_DISCOVERED(可注入失败)
 *  - 写入:仅当服务已发现;合法电压帧回 ACK(01)并更新内部电压档,
 *          非法帧回 ACK(00),内部档位不变
 */
class MockBleClient(private val scenario: MockScenario = MockScenario()) : BleClient {

    /** 测试/兼容入口:注入连接失败(仅演示模式有意义)。 */
    var injectConnectFail: Boolean = false

    /** 测试/兼容入口:注入写入失败(仅演示模式有意义)。 */
    var injectWriteFail: Boolean = false

    private val _state = MutableStateFlow(BleConnState.DISCONNECTED)
    override val state: StateFlow<BleConnState> = _state.asStateFlow()

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 16)
    override val incoming: SharedFlow<ByteArray> = _incoming.asSharedFlow()

    private val _events = MutableSharedFlow<BleEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<BleEvent> = _events.asSharedFlow()

    /** 模拟车机当前电压档,测试断言与页面展示用。 */
    private val _simulatedVoltage = MutableStateFlow<VoltageLevel?>(null)
    val simulatedVoltage: StateFlow<VoltageLevel?> = _simulatedVoltage.asStateFlow()

    /** 操作代数:断开会使命令进行中的连接流程失效(防"断开后又变回已连接"的竞态)。 */
    private var opGeneration = 0

    override fun scan(namePrefix: String?): Flow<BleDevice> = flow {
        var i = 0
        while (true) {
            delay(scenario.scanIntervalMs)
            val d = scenario.fakeDevices[i % scenario.fakeDevices.size]
            if (namePrefix.isNullOrBlank() || d.name?.startsWith(namePrefix, ignoreCase = true) == true) {
                emit(d)
            }
            i++
        }
    }

    override suspend fun connect(device: BleDevice): Boolean {
        if (_state.value != BleConnState.DISCONNECTED) return false
        val gen = ++opGeneration
        val t0 = System.currentTimeMillis()
        NiuBleLog.i("CONN_START", "addr=${device.address} name=${device.name}")
        _state.value = BleConnState.CONNECTING
        delay(scenario.connectDelayMs)
        if (gen != opGeneration) {
            NiuBleLog.w("CONN_ABORTED", "连接流程被断开打断 (耗时${System.currentTimeMillis() - t0}ms)")
            return false // 中途被断开,不得继续推进状态
        }
        if (scenario.failConnect || injectConnectFail) {
            val reason = "模拟:连接失败(${scenario.connectFailReason})" + if (injectConnectFail) " [注入]" else ""
            NiuBleLog.e("CONN_FAIL", "$reason 耗时${System.currentTimeMillis() - t0}ms")
            _state.value = BleConnState.DISCONNECTED
            _events.emit(BleEvent.Error(reason))
            return false
        }
        _state.value = BleConnState.CONNECTED
        delay(scenario.serviceDiscoverDelayMs)
        if (gen != opGeneration) {
            NiuBleLog.w("CONN_ABORTED", "发现服务前被断开 (耗时${System.currentTimeMillis() - t0}ms)")
            return false // 断开竞态守卫
        }
        _state.value = BleConnState.SERVICE_DISCOVERED
        NiuBleLog.i("CONN_READY", "服务发现完成 耗时${System.currentTimeMillis() - t0}ms")
        return true
    }

    override suspend fun disconnect() {
        if (_state.value == BleConnState.DISCONNECTED) return
        opGeneration++ // 使进行中的连接流程失效
        NiuBleLog.i("DISCONN_START", "state=${_state.value}")
        _state.value = BleConnState.DISCONNECTING
        delay(scenario.disconnectDelayMs)
        if (_state.value == BleConnState.DISCONNECTING) {
            _state.value = BleConnState.DISCONNECTED
            NiuBleLog.i("DISCONN_OK")
            _events.emit(BleEvent.Disconnected)
        }
    }

    override suspend fun write(data: ByteArray): Result<Unit> {
        if (_state.value != BleConnState.SERVICE_DISCOVERED) {
            NiuBleLog.e("WRITE_FAIL", "未连接或服务未发现 state=${_state.value} hex=${HexCodec.toHex(data, "")}")
            return Result.failure(IllegalStateException("未连接或服务未发现"))
        }
        if (scenario.failWrite || injectWriteFail) {
            NiuBleLog.e("WRITE_FAIL", "模拟:写入超时${if (injectWriteFail) " [注入]" else ""} hex=${HexCodec.toHex(data, "")}")
            return Result.failure(IOException("模拟:写入超时"))
        }
        val t0 = System.currentTimeMillis()
        delay(scenario.ackDelayMs)
        val parsed = NiuFrameParser.parse(data)
        if (parsed is NiuFrameParser.Result.VoltageFrame) {
            _simulatedVoltage.value = parsed.level
        }
        val known = parsed != null
        _incoming.emit(scenario.ack(known))
        NiuBleLog.i(
            if (known) "WRITE_OK" else "WRITE_REJECTED",
            "${NiuFrameParser.describe(data)} hex=${HexCodec.toHex(data, "")} " +
                "ack=${if (known) "01成功" else "00失败"} 耗时${System.currentTimeMillis() - t0}ms",
        )
        return Result.success(Unit)
    }
}
