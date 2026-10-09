package com.wenzhan.toolbox.core.niu

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * 真机车机蓝牙实现(里程碑2)。
 *
 * 流程对齐教程与逆向结论:
 *  - 扫描:系统 BLE 扫描,名称过滤在流内完成(NIU Link / NIU Link+ 等由页面层 NiuDeviceFilter 精判)
 *  - 连接:connectGatt(TRANSPORT_LE) → 发现服务 → NiuGattMatcher 按「8ec94e 基型 + 特征属性」
 *    自动挑选服务与收/发特征(真实设备 UUID 尾段会变,不能精确匹配);基型不命中时回退旧 FF00/FF01
 *  - 收:订阅 NOTIFY 特征(8ec94e31 类) → incoming 流
 *  - 发:WRITE / WRITE_NO_RESPONSE 特征(8ec94e32 类),写入用 WRITE_TYPE_NO_RESPONSE,串行排队
 *
 * 权限(BLUETOOTH_SCAN/CONNECT)由页面在进入真实模式时申请;本类内所有蓝牙调用容忍权限缺失
 * (SecurityException 会被捕获并转为错误事件/日志)。
 */
@SuppressLint("MissingPermission")
class RealBleClient(context: Context) : BleClient {

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter?
        get() = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(BleConnState.DISCONNECTED)
    override val state: StateFlow<BleConnState> = _state.asStateFlow()

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 32)
    override val incoming: SharedFlow<ByteArray> = _incoming.asSharedFlow()

    private val _events = MutableSharedFlow<BleEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<BleEvent> = _events.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var serviceUuid: UUID? = null
    private var notifyChar: UUID? = null
    private var writeChar: UUID? = null

    private val writeMutex = Mutex()
    private var writeDone: CompletableDeferred<Boolean>? = null
    private var connectDone: CompletableDeferred<Boolean>? = null
    private val opGen = AtomicInteger(0)

    /** 最近一次连接失败的具体原因(供 UI 展示,如"连到的是音箱/其他设备")。 */
    @Volatile var lastFailReason: String? = null

    // ---- 会话统计(断开时输出摘要,方便导出分析) ----
    private var statWrites = 0
    private var statWriteFails = 0
    private var statNotifies = 0
    private var connStartMs = 0L

    // ---------------- 扫描 ----------------

    override fun scan(namePrefix: String?): Flow<BleDevice> = callbackFlow {
        val a = adapter
        if (a == null || !a.isEnabled) {
            NiuBleLog.e("SCAN_FAIL", "蓝牙适配器不可用或未开启")
            _events.tryEmit(BleEvent.Error("蓝牙未开启,请先打开手机蓝牙"))
            close()
            return@callbackFlow
        }
        val seen = HashMap<String, Boolean>()
        val lastLogged = HashMap<String, Long>() // 同设备日志限流:每 5s 一条,避免广播刷屏
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name
                val d = BleDevice(result.device.address, name, result.rssi)
                // 同设备首次或名字更新才上报,减少刷屏
                if (seen.put(d.address, true) == null || name != null) {
                    if (namePrefix.isNullOrBlank() ||
                        d.name?.startsWith(namePrefix, ignoreCase = true) == true ||
                        (namePrefix.equals("NIU", ignoreCase = true) && NiuDeviceFilter.isNiuVehicle(d.name))
                    ) {
                        val now = System.currentTimeMillis()
                        if (now - (lastLogged[d.address] ?: 0) >= 5000) {
                            lastLogged[d.address] = now
                            NiuBleLog.i("SCAN_FOUND", "addr=${d.address} name=$name rssi=${d.rssi}")
                        }
                        trySend(d)
                    }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                NiuBleLog.e("SCAN_FAIL", "errorCode=$errorCode")
                _events.tryEmit(BleEvent.Error("扫描失败(code=$errorCode),请重试或重启蓝牙"))
                close()
            }
        }
        NiuBleLog.i("SCAN_START", "prefix=$namePrefix btOn=${a.isEnabled}")
        try {
            a.bluetoothLeScanner?.startScan(cb)
        } catch (e: Exception) {
            NiuBleLog.e("SCAN_FAIL", "startScan 异常: ${e.message}")
            _events.tryEmit(BleEvent.Error("扫描启动失败:${e.message}"))
            close()
            return@callbackFlow
        }
        awaitClose {
            NiuBleLog.i("SCAN_STOP")
            runCatching { a.bluetoothLeScanner?.stopScan(cb) }
        }
    }

    // ---------------- 连接 ----------------

    override suspend fun connect(device: BleDevice): Boolean {
        val a = adapter
        if (a == null || !a.isEnabled) {
            _events.emit(BleEvent.Error("蓝牙未开启,请先打开手机蓝牙"))
            return false
        }
        if (_state.value != BleConnState.DISCONNECTED) return false
        opGen.incrementAndGet()
        _state.value = BleConnState.CONNECTING
        val bond = runCatching { a.getRemoteDevice(device.address).bondState }.getOrNull()
        val bondStr = when (bond) {
            BluetoothDevice.BOND_BONDED -> "已配对"
            BluetoothDevice.BOND_BONDING -> "配对中"
            else -> "未配对"
        }
        statWrites = 0; statWriteFails = 0; statNotifies = 0
        connStartMs = System.currentTimeMillis()
        lastFailReason = null
        NiuBleLog.i("CONN_START", "addr=${device.address} name=${device.name} bond=$bondStr")
        val done = CompletableDeferred<Boolean>()
        connectDone = done
        val g = try {
            a.getRemoteDevice(device.address)
                .connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: Exception) {
            NiuBleLog.e("CONN_FAIL", "connectGatt 异常: ${e.message}")
            _state.value = BleConnState.DISCONNECTED
            _events.emit(BleEvent.Error("连接异常:${e.message}"))
            connectDone = null
            return false
        }
        gatt = g
        val ok = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { done.await() } ?: false
        connectDone = null
        if (!ok) {
            val reason = lastFailReason ?: "连接超时:车机不在范围/未上电,或需先在小牛官方 APP 配对一次"
            NiuBleLog.e("CONN_FAIL", "$reason (耗时${CONNECT_TIMEOUT_MS}ms 内未完成)")
            _events.emit(BleEvent.Error(reason))
            runCatching { g.disconnect(); g.close() }
            if (gatt === g) gatt = null
            _state.value = BleConnState.DISCONNECTED
            lastFailReason = null
        }
        return ok
    }

    override suspend fun disconnect() {
        val g = gatt ?: return
        opGen.incrementAndGet()
        NiuBleLog.i("DISCONN_START", "state=${_state.value}")
        runCatching { g.disconnect() }
        // onConnectionStateChange 回调里会 close;兜底 1s 后强制释放
        scope.launch {
            kotlinx.coroutines.delay(1000)
            runCatching { g.close() }
        }
    }

    // ---------------- 写入 ----------------

    override suspend fun write(data: ByteArray): Result<Unit> = writeMutex.withLock {
        val g = gatt
        val svc = serviceUuid
        val wc = writeChar
        if (g == null || svc == null || wc == null || _state.value != BleConnState.SERVICE_DISCOVERED) {
            NiuBleLog.e("WRITE_FAIL", "未连接或服务/特征未就绪 state=${_state.value}")
            return Result.failure(IllegalStateException("未连接或服务未发现"))
        }
        val characteristic = g.getService(svc)?.getCharacteristic(wc)
        if (characteristic == null) {
            NiuBleLog.e("WRITE_FAIL", "写入特征不存在 svc=$svc char=$wc")
            return Result.failure(IOException("写入特征不存在"))
        }
        val done = CompletableDeferred<Boolean>()
        writeDone = done
        val t0 = System.currentTimeMillis()
        val launched = try {
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(characteristic, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = data
                @Suppress("DEPRECATION")
                g.writeCharacteristic(characteristic)
            }
        } catch (e: Exception) {
            NiuBleLog.e("WRITE_FAIL", "write 异常: ${e.message}")
            false
        }
        if (!launched) {
            NiuBleLog.e("WRITE_FAIL", "writeCharacteristic 未受理")
            return Result.failure(IOException("写入未受理,请重试"))
        }
        val ok = withTimeoutOrNull(WRITE_TIMEOUT_MS) { done.await() } ?: false
        if (ok) {
            NiuBleLog.i("WRITE_OK", "${NiuFrameParser.describe(data)} hex=${HexCodec.toHex(data, "")} 耗时${System.currentTimeMillis() - t0}ms")
            statWrites++
            Result.success(Unit)
        } else {
            statWriteFails++
            NiuBleLog.e("WRITE_FAIL", "写入超时/失败 hex=${HexCodec.toHex(data, "")}")
            Result.failure(IOException("写入超时,请重试"))
        }
    }

    // ---------------- GATT 回调 ----------------

    private fun propertyNames(props: Int): Set<String> = buildSet {
        if (props and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("read")
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("write")
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("write_no_response")
        if (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("notify")
        if (props and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("indicate")
    }

    private val gattCallback = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            NiuBleLog.i("GATT_STATE", "status=$status newState=$newState")
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        NiuBleLog.w("GATT_STATE", "已连接但 status=$status")
                    }
                    _state.value = BleConnState.CONNECTED
                    NiuBleLog.i("CONN_CONNECTED", "GATT 已连接,开始发现服务")
                    runCatching { g.discoverServices() }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val wasActive = _state.value != BleConnState.DISCONNECTED
                    NiuBleLog.i("DISCONN_OK", "GATT 断开 status=$status 会话统计: " +
                        "连接时长=${(System.currentTimeMillis() - connStartMs) / 1000}s " +
                        "写入成功=$statWrites 写入失败=$statWriteFails 收到回包=$statNotifies")
                    statWrites = 0; statWriteFails = 0; statNotifies = 0
                    _state.value = BleConnState.DISCONNECTED
                    runCatching { g.close() }
                    if (gatt === g) gatt = null
                    if (wasActive) {
                        _events.tryEmit(BleEvent.Disconnected)
                        connectDone?.complete(false)
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastFailReason = "发现服务失败(status=$status),请重试"
                NiuBleLog.e("SERVICE_FAIL", lastFailReason ?: "")
                connectDone?.complete(false)
                return
            }
            // 打印全部服务与特征(日志分析用)
            val services: Map<String, Map<String, Set<String>>> = g.services.associate { svc ->
                svc.uuid.toString() to svc.characteristics.associate { c ->
                    c.uuid.toString() to propertyNames(c.properties)
                }
            }
            services.forEach { (s, chars) ->
                NiuBleLog.i("GATT_SERVICE", "service=$s chars=$chars")
            }
            // 结构化识别:基型 + 属性;未命中回退旧 FF00/FF01
            val svcUuidStr = NiuGattMatcher.pickService(services)
                ?: services.keys.firstOrNull { it.equals(NiuUuids.LEGACY_SERVICE.toString(), true) }
            if (svcUuidStr == null) {
                lastFailReason = "该设备没有车机通信服务(8ec94e 基型),可能是蓝牙音箱/其他设备,请选真正的车机(NIU Link)"
                NiuBleLog.e("SERVICE_FAIL", lastFailReason ?: "")
                connectDone?.complete(false)
                return
            }
            val chars = services[svcUuidStr] ?: emptyMap()
            var notifyU = NiuGattMatcher.pickNotify(chars)
            var writeU = NiuGattMatcher.pickWrite(chars)
            if (svcUuidStr.equals(NiuUuids.LEGACY_SERVICE.toString(), true) && notifyU == null && writeU == null) {
                // 旧模块:FF01 一特征兼任收发
                NiuBleLog.w("SERVICE_MATCH", "回退旧 FF00/FF01 模式")
                notifyU = NiuUuids.LEGACY_WRITE_CHAR.toString()
                writeU = notifyU
            }
            if (notifyU == null || writeU == null) {
                lastFailReason = "车机服务内缺少 notify/write 特征,可能为其他设备或固件异常"
                NiuBleLog.e("SERVICE_FAIL", lastFailReason ?: "")
                connectDone?.complete(false)
                return
            }
            val svcUuid = UUID.fromString(svcUuidStr)
            val nChar = g.getService(svcUuid)?.getCharacteristic(UUID.fromString(notifyU))
            if (nChar == null) {
                NiuBleLog.e("SERVICE_FAIL", "notify 特征对象获取失败")
                connectDone?.complete(false)
                return
            }
            NiuBleLog.i("SERVICE_MATCH", "service=$svcUuidStr notify=$notifyU write=$writeU")
            // 订阅通知(写 CCCD 描述符)
            runCatching {
                g.setCharacteristicNotification(nChar, true)
                val cccd = nChar.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }.onFailure {
                NiuBleLog.e("SERVICE_FAIL", "订阅通知异常: ${it.message}")
                connectDone?.complete(false)
            }
            serviceUuid = svcUuid
            notifyChar = UUID.fromString(notifyU)
            writeChar = UUID.fromString(writeU)
            // SERVICE_DISCOVERED 状态在 onDescriptorWrite 成功后置位
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.uuid.toString() == "00002902-0000-1000-8000-00805f9b34fb") {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    _state.value = BleConnState.SERVICE_DISCOVERED
                    NiuBleLog.i("CONN_READY", "通知订阅成功,服务就绪")
                    connectDone?.complete(true)
                } else {
                    NiuBleLog.e("SERVICE_FAIL", "订阅通知失败 status=$status")
                    connectDone?.complete(false)
                }
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            NiuBleLog.i("GATT_WRITE_CB", "status=$status")
            writeDone?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        // API 33+:直接带 value
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            val hex = HexCodec.toHex(value, "")
            statNotifies++
            NiuBleLog.i("NOTIFY", "hex=$hex")
            _incoming.tryEmit(value)
        }

        // API 31/32 兼容
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            val hex = HexCodec.toHex(value, "")
            statNotifies++
            NiuBleLog.i("NOTIFY", "hex=$hex")
            _incoming.tryEmit(value)
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000L
        private const val WRITE_TIMEOUT_MS = 5_000L
    }
}
