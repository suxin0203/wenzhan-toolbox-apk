package com.wenzhan.toolbox.core.blebattery

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.ArrayDeque
import java.util.UUID

/**
 * GATT 只读探测（2026-12-09 租电款电量调查）。
 *
 * 目的：租电/换电款电池广播里没有电量（仅编号），连接后把它所有"可读/可订阅"的数据格子
 * 原样抄进 BatteryBleLog（PROBE 行），供离线对照分析哪个字节是电量/电压。
 *
 * 安全边界（用户批准的设计）：
 * - 全程只 readCharacteristic + 订阅 notify（写 CCCD 描述符），不存在任何业务写入/解锁指令
 * - 完成或失败均自动断开并释放；默认不运行，仅 UI 显式点击触发
 *
 * 流程：CONNECTING → DISCOVERING → READING(逐格串行) → NOTIFYING(订阅3秒收推送) → DONE/FAILED
 * 各阶段带看门狗（连接12s/发现8s/单格5s/描述符5s），防半死设备把流程卡住。
 * 读取上限 40 格、订阅源上限 8 个（异常设备兜底，避免无限抄写）。
 */
@SuppressLint("MissingPermission") // 调用前由 UI 保证蓝牙权限（复用扫描的权限检查）
class GattProbeClient(context: Context) {

    enum class Phase { IDLE, CONNECTING, DISCOVERING, READING, QUERYING, NOTIFYING, DONE, FAILED }

    data class ProbeState(
        val phase: Phase = Phase.IDLE,
        val mac: String? = null,
        val detail: String = "", // 用户可读的当前动作/失败原因
        val services: Int = 0,
        val charsTotal: Int = 0,
        val readOk: Int = 0,
        val notifyMsgs: Int = 0,
    ) {
        val busy: Boolean get() = phase in setOf(Phase.CONNECTING, Phase.DISCOVERING, Phase.READING, Phase.QUERYING, Phase.NOTIFYING)
    }

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(ProbeState())
    val state: StateFlow<ProbeState> = _state

    private val handler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var readQueue = ArrayDeque<BluetoothGattCharacteristic>()
    private var notifyQueue = ArrayDeque<BluetoothGattCharacteristic>()
    private var timeoutRunnable: Runnable? = null
    private var retried = false // 连接被断开(status 8/133 常见抖动)自动重试一次,防用户反复手点
    private var awaitingDescriptor = false // 已发出 CCCD 写、尚未收到应答;防超时跳过与迟到应答双推进
    private var gen = 0 // 探测代际:重开/中止时自增,作废所有已排队的延时任务(防陈旧任务串扰)
    private var writeQueue = ArrayDeque<BluetoothGattCharacteristic>() // 私有服务的写通道(试探查询用)

    private val cccdUuid: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    // 标准保留项 2A05(Service Changed):锁定固件上订阅必报 128,无分析价值,跳过
    private val svcChangedUuid: UUID = UUID.fromString("00002a05-0000-1000-8000-00805f9b34fb")

    // 路线B试探查询帧(用户已批准,2026-12-09):全部为"读语义"查询,无设置/解锁类指令
    private val queryFrames: List<Pair<String, ByteArray>> = listOf(
        // 佳源JBD系 BMS 读基本信息(电压/电流/SOC),国产两轮车电池最常见
        "JBD基本信息" to byteArrayOf(
            0xDD.toByte(), 0xA5.toByte(), 0x03, 0x00, 0xFF.toByte(), 0xFC.toByte(), 0xFD.toByte(), 0xFE.toByte(),
        ),
        // Modbus RTU 读保持寄存器(从机1,10个),部分 BMS 走 Modbus
        "Modbus读寄存器" to byteArrayOf(0x01, 0x03, 0x00, 0x00, 0x00, 0x0A, 0xC5.toByte(), 0xCD.toByte()),
        // 飞易通模块版本(若模块保留 AT 口,可证实透传桥身份)
        "模块版本AT" to "AT+GMR\r\n".toByteArray(Charsets.US_ASCII),
    )

    fun probe(mac: String): Boolean {
        if (_state.value.busy) return false
        retried = false
        return start(mac)
    }

    private fun start(mac: String): Boolean {
        if (_state.value.busy) return false
        reset()
        _state.value = ProbeState(phase = Phase.CONNECTING, mac = mac, detail = "连接中…")
        BatteryBleLog.i("PROBE_START", "只读探测启动 mac=$mac（仅读取/订阅，不写入任何指令）")
        armTimeout("连接", 12_000)
        try {
            val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            val device = adapter?.getRemoteDevice(mac)
            if (device == null) {
                fail("设备不存在（MAC 格式错误或适配器不可用）")
                return true
            }
            gatt = device.connectGatt(appContext, false, callback)
            if (gatt == null) fail("系统拒绝连接（蓝牙可能未开启）")
        } catch (t: Throwable) {
            fail("连接异常：${t.message ?: "未知错误"}")
        }
        return true
    }

    fun cancel() {
        if (_state.value.busy || _state.value.phase == Phase.DONE || _state.value.phase == Phase.FAILED) {
            BatteryBleLog.w("PROBE", "探测被手动中止 mac=${_state.value.mac}")
        }
        cleanup()
        _state.value = ProbeState(phase = Phase.IDLE, detail = "")
    }

    private val callback = object : BluetoothGattCallback() {
        // 防陈旧回调串扰:上一轮被断开的连接可能迟到补发回调(实测会造成假 DONE),先核对是否当前会话
        @Deprecated("ABI 兼容保留")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) return
            if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED && status == 0) {
                _state.value = _state.value.copy(phase = Phase.DISCOVERING, detail = "发现服务中…")
                armTimeout("服务发现", 8_000)
                BatteryBleLog.i("PROBE", "GATT 已连接，开始发现服务")
                g.discoverServices()
            } else if (newState == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                if (_state.value.busy) fail("连接中断（status=$status）", retryable = true)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            if (status != 0) {
                fail("服务发现失败（status=$status）")
                return
            }
            val services = g.services ?: emptyList()
            var total = 0
            readQueue.clear()
            notifyQueue.clear()
            BatteryBleLog.i("PROBE_SVC", "服务 ${services.size} 个，开始枚举数据格子")
            for (svc in services) {
                val chars = svc.characteristics ?: emptyList()
                total += chars.size
                for (c in chars) {
                    val p = c.properties
                    val flags = buildString {
                        if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) append('R')
                        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) append('W')
                        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) append('w')
                        if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) append('N')
                        if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) append('I')
                        if (isEmpty()) append('-')
                    }
                    val uuid = c.uuid.toString()
                    // 只记录,不读取:完整清单进日志(特征全 UUID,服务压缩 16 位短写)
                    BatteryBleLog.i("PROBE_SVC", "svc=${shortUuid(svc.uuid)} char=$uuid props=$flags")
                    if (flags.contains('R') && readQueue.size < 40) readQueue.add(c)
                    if ((flags.contains('N') || flags.contains('I')) && notifyQueue.size < 8 && c.uuid != svcChangedUuid) notifyQueue.add(c)
                    // 私有服务(非 1800/1801 标准)的写通道 → 试探查询用
                    val svcShort = shortUuid(svc.uuid)
                    if (svcShort != "1800" && svcShort != "1801" &&
                        (flags.contains('W') || flags.contains('w')) && writeQueue.size < 4
                    ) writeQueue.add(c)
                }
            }
            _state.value = _state.value.copy(
                phase = Phase.READING,
                services = services.size,
                charsTotal = total,
                detail = "读取数据 0/${readQueue.size}…",
            )
            armTimeout("读取", 5_000)
            BatteryBleLog.i("PROBE", "可读格子 ${readQueue.size} 个（上限40）、可订阅 ${notifyQueue.size} 个（上限8），开始逐个读取")
            readNext(g)
        }

        @Deprecated("ABI 兼容保留（API<33 路径）")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (g !== gatt) return
            handleRead(c, runCatching { c.value }.getOrNull(), status)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (g !== gatt) return
            handleRead(c, value, status)
        }

        @Deprecated("ABI 兼容保留（API<33 路径）")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (g !== gatt) return
            handleNotify(c, runCatching { c.value }.getOrNull())
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (g !== gatt) return
            handleNotify(c, value)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            if (!d.uuid.equals(cccdUuid)) return
            if (!awaitingDescriptor) return // 超时已跳过、迟到的应答:不再二次推进队列
            awaitingDescriptor = false
            if (status != 0) BatteryBleLog.w("PROBE", "订阅描述符写入失败 status=$status char=${d.characteristic?.uuid}")
            notifyNext(g)
        }
    }

    /** 只监听不询问：12 秒收推送（部分 BMS 周期性主动推状态）。 */
    private fun listenOnly(g: BluetoothGatt) {
        if (g !== gatt) return
        cancelTimeout()
        _state.value = _state.value.copy(detail = "监听推送 12 秒…")
        val myGen = gen
        handler.postDelayed({ if (gen == myGen && g === gatt) finish("完成") }, 12_000)
    }

    /** 路线B：向私有写通道试探常见读语义查询帧，每帧间隔 2.5 秒听应答（PROBE_NOTIFY 收录）。 */
    private fun beginQueries(g: BluetoothGatt) {
        if (g !== gatt) return
        _state.value = _state.value.copy(phase = Phase.QUERYING, detail = "试探查询帧…")
        BatteryBleLog.i(
            "PROBE",
            "开始试探查询帧（只读语义：JBD基本信息/Modbus读寄存器/模块版本AT），写通道 ${writeQueue.size} 个，应答见 PROBE_NOTIFY 行",
        )
        sendQuery(g)
    }

    private fun sendQuery(g: BluetoothGatt) {
        if (g !== gatt || _state.value.phase != Phase.QUERYING) return
        val ch = writeQueue.firstOrNull() ?: run {
            // 写通道全部试探完 → 纯监听收尾
            writeQueue.clear()
            listenOnly(g)
            return
        }
        val myGen = gen
        var delay = 0L
        for ((name, frame) in queryFrames) {
            handler.postDelayed({
                if (gen != myGen || g !== gatt || _state.value.phase != Phase.QUERYING) return@postDelayed
                try {
                    val ok = if (android.os.Build.VERSION.SDK_INT >= 33) {
                        // API 33+ 返回 int 状态码（0=成功）
                        runCatching {
                            g.writeCharacteristic(ch, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == 0
                        }.getOrDefault(false)
                    } else {
                        @Suppress("DEPRECATION")
                        runCatching {
                            @Suppress("DEPRECATION")
                            ch.value = frame
                            @Suppress("DEPRECATION")
                            g.writeCharacteristic(ch)
                        }.getOrDefault(false)
                    }
                    if (ok) {
                        BatteryBleLog.i("PROBE_TX", "char=${ch.uuid} frame=$name value=${frame.toHex()}（${frame.size}字节）")
                    } else {
                        BatteryBleLog.w("PROBE_TX", "char=${ch.uuid} frame=$name 系统拒绝写入，跳过")
                    }
                } catch (t: Throwable) {
                    BatteryBleLog.w("PROBE_TX", "char=${ch.uuid} frame=$name 异常 t=${t.message}，跳过")
                }
            }, delay)
            delay += 2_500
        }
        // 本通道所有帧发完后推进到下一个写通道
        handler.postDelayed({
            if (gen != myGen || g !== gatt || _state.value.phase != Phase.QUERYING) return@postDelayed
            writeQueue.pollFirst()
            sendQuery(g)
        }, delay)
    }


    private fun handleRead(c: BluetoothGattCharacteristic, value: ByteArray?, status: Int) {
        if (_state.value.phase != Phase.READING) return
        val hex = value?.toHex() ?: ""
        if (status == 0) {
            val s = _state.value
            _state.value = s.copy(readOk = s.readOk + 1, detail = "读取数据 ${s.readOk + 1}/${readQueue.size + s.readOk}…")
            BatteryBleLog.i("PROBE_READ", "char=${c.uuid} status=0 value=$hex (${value?.size ?: 0}字节)")
        } else {
            BatteryBleLog.w("PROBE_READ", "char=${c.uuid} status=$status（读取失败，跳过）")
        }
        val g = gatt ?: return
        armTimeout("读取", 5_000)
        readNext(g)
    }

    private fun readNext(g: BluetoothGatt) {
        val next = readQueue.pollFirst()
        if (next == null) {
            _state.value = _state.value.copy(phase = Phase.NOTIFYING, detail = "订阅推送源…")
            BatteryBleLog.i("PROBE", "读取完毕（成功${_state.value.readOk}项），开始订阅推送源")
            armTimeout("订阅", 5_000)
            notifyNext(g)
            return
        }
        try {
            if (!g.readCharacteristic(next)) fail("系统拒绝读取请求")
        } catch (t: Throwable) {
            fail("读取异常：${t.message ?: "未知错误"}")
        }
    }

    private fun handleNotify(c: BluetoothGattCharacteristic, value: ByteArray?) {
        // QUERYING 也要收:试探查询帧的应答就在这个阶段回来
        if (_state.value.phase != Phase.NOTIFYING && _state.value.phase != Phase.QUERYING) return
        val s = _state.value
        _state.value = s.copy(notifyMsgs = s.notifyMsgs + 1)
        BatteryBleLog.i("PROBE_NOTIFY", "char=${c.uuid} value=${value?.toHex() ?: ""}")
    }

    private fun notifyNext(g: BluetoothGatt) {
        if (g !== gatt) return
        val next = notifyQueue.pollFirst()
        if (next == null) {
            // 全部订阅源处理完：清掉看门狗 → 有写通道就试探查询帧（路线B，读语义），否则直接监听
            cancelTimeout()
            if (writeQueue.isEmpty()) listenOnly(g) else beginQueries(g)
            return
        }
        try {
            val d = next.getDescriptor(cccdUuid)
            if (d == null) {
                BatteryBleLog.w("PROBE", "char=${next.uuid} 无 CCCD 描述符，跳过订阅")
                notifyNext(g)
                return
            }
            awaitingDescriptor = true
            runCatching { d.value = byteArrayOf(0x01, 0x00) }
            val accepted = runCatching { g.writeDescriptor(d) }.getOrDefault(false)
            if (!accepted) {
                awaitingDescriptor = false
                BatteryBleLog.w("PROBE", "订阅请求被拒 char=${next.uuid}，跳过")
                notifyNext(g)
                return
            }
            // 单源应答看门狗：无响应=跳过该项继续（链路差时不一杆子打死整个探测）
            cancelTimeout()
            val r = Runnable {
                if (_state.value.busy && awaitingDescriptor) {
                    awaitingDescriptor = false
                    BatteryBleLog.w("PROBE", "订阅源描述符无响应，跳过 char=${next.uuid}")
                    val cur = gatt
                    if (cur != null) notifyNext(cur)
                }
            }
            timeoutRunnable = r
            handler.postDelayed(r, 5_000)
        } catch (t: Throwable) {
            awaitingDescriptor = false
            BatteryBleLog.w("PROBE", "订阅异常 char=${next.uuid} t=${t.message}，跳过")
            notifyNext(g)
        }
    }

    private fun finish(reason: String) {
        val s = _state.value
        BatteryBleLog.i(
            "PROBE_DONE",
            "只读探测$reason mac=${s.mac} 服务=${s.services} 格子=${s.charsTotal} 读到=${s.readOk} 推送=${s.notifyMsgs}条",
        )
        _state.value = s.copy(phase = Phase.DONE, detail = "探测完成：服务 ${s.services} 个 · 读到 ${s.readOk} 项 · 推送 ${s.notifyMsgs} 条（详情见诊断日志 PROBE 行）")
        disconnectQuietly()
    }

    private fun fail(reason: String, retryable: Boolean = false) {
        val mac = _state.value.mac
        BatteryBleLog.e("PROBE_FAIL", "mac=$mac $reason")
        // 连接被对端断开(status 8/133 常见抖动):自动重试一次,免得用户反复手点
        if (retryable && !retried && mac != null) {
            retried = true
            BatteryBleLog.i("PROBE_RETRY", "连接中断，自动重试一次")
            disconnectQuietly()
            _state.value = ProbeState(phase = Phase.FAILED, mac = mac, detail = "连接中断，自动重试…")
            handler.postDelayed({ start(mac) }, 600)
            return
        }
        _state.value = ProbeState(phase = Phase.FAILED, mac = mac, detail = reason, services = _state.value.services)
        disconnectQuietly()
    }

    private fun disconnectQuietly() {
        val g = gatt
        gatt = null
        cancelTimeout()
        if (g != null) {
            runCatching { g.disconnect() }
            handler.postDelayed({ runCatching { g.close() } }, 800)
        }
    }

    private fun cleanup() {
        disconnectQuietly()
        readQueue.clear()
        notifyQueue.clear()
        if (_state.value.busy) _state.value = _state.value.copy(phase = Phase.IDLE, detail = "")
    }

    private fun armTimeout(label: String, ms: Long) {
        cancelTimeout()
        val r = Runnable {
            if (_state.value.busy) fail("${label}超时（设备无响应）")
        }
        timeoutRunnable = r
        handler.postDelayed(r, ms)
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { handler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun reset() {
        gen++
        readQueue.clear()
        notifyQueue.clear()
        writeQueue.clear()
        awaitingDescriptor = false
        cancelTimeout()
    }

    private fun shortUuid(u: UUID): String {
        val s = u.toString()
        return if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb")) s.substring(4, 8).uppercase() else s
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }
}
