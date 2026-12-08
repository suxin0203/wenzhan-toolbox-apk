package com.wenzhan.toolbox.core.blebattery

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharedFlow
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * 电池广播扫描器：只扫描解析，不建立连接（协议即设备名）。
 *
 * 设计取舍：
 * - 不按 0xFFF0 服务 UUID 过滤：内测期需要看到周边全部广播以验证格式假设、
 *   排查未适配电池（如租电/换电款），过滤交给解析层（extractCandidate/parseBattery）
 * - 前台 BALANCED：系统约 1s 批量回调一次——电量广播本来更新就慢，低延迟只会刷屏费电
 * - 所有系统回调异常（权限撤销/蓝牙半路关闭）转成用户可读错误，不抛出
 *
 * 日志规范（v0.7.1 整改：此前误写入 NiuBleLog 导致蓝牙电显导出为空，已改投 BatteryBleLog）：
 * - 每条广播一行全量记录：name/mac/rssi/服务UUID/厂商数据hex/服务数据hex/发射功率/原始载荷hex
 * - 分类行：BATT=电池格式命中  RENT=租电/换电款(仅编号无电量,可绑定)  SUSP=疑似电池(含SOC未过严格解析)  ADV=普通设备(含无名)
 * - SCAN_START 重置计数，SCAN_STOP 输出本次汇总（广播数/去重设备数/命中数），一眼判断扫没扫到
 */
class BatteryBleScanner(private val context: Context) {

    /** 每条广播一个事件（含非电池设备，UI 按需过滤）；soc/code 仅电池广播名解析成功时非空；timeMs 为广播到达时刻（UI 展示用，避免渲染时刻误导为"一直在刷新"）。 */
    data class RadioEvent(
        val rawName: String?,
        val mac: String,
        val rssi: Int,
        val soc: Int? = null,
        val code: String? = null,
        val timeMs: Long = System.currentTimeMillis(),
    )

    private val _events = MutableSharedFlow<RadioEvent>(extraBufferCapacity = 1024)
    val events: SharedFlow<RadioEvent> = _events

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors: SharedFlow<String> = _errors

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    private var callback: ScanCallback? = null

    // 本次扫描会话计数（SCAN_STOP 汇总用）
    private val advCount = AtomicInteger()
    private val battCount = AtomicInteger()
    private val suspCount = AtomicInteger()
    private val seenMacs: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun permissionsOk(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    fun bluetoothOn(): Boolean = adapter()?.isEnabled == true

    private fun adapter() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    /** 启动扫描。返回 null 表示成功，否则为用户可读错误文案。 */
    fun start(): String? {
        if (!permissionsOk()) {
            val msg = "缺少「附近的设备」蓝牙权限，请在系统设置中允许后重试"
            BatteryBleLog.e("PERMISSION", "start rejected: 权限不足")
            return msg
        }
        val ad = adapter() ?: run {
            BatteryBleLog.e("ADAPTER", "设备无蓝牙适配器")
            return "该设备不支持蓝牙"
        }
        if (!ad.isEnabled) {
            BatteryBleLog.w("BLUETOOTH", "蓝牙未开启")
            return "蓝牙未开启，请先打开系统蓝牙"
        }
        if (_scanning.value) return null
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = try {
                    result.scanRecord?.deviceName
                } catch (_: SecurityException) {
                    null
                }
                val mac = result.device?.address ?: return
                val rssi = result.rssi
                val detail = try {
                    advDetail(result)
                } catch (_: Throwable) {
                    ""
                }
                advCount.incrementAndGet()
                seenMacs.add(mac)
                val cand = try {
                    BleBatteryParser.extractCandidate(name)
                } catch (_: Throwable) {
                    null
                }
                val codeOnly = try {
                    BleBatteryParser.extractCodeOnly(name)
                } catch (_: Throwable) {
                    null
                }
                when {
                    cand != null -> {
                        battCount.incrementAndGet()
                        BatteryBleLog.i("BATT", "name=$name mac=$mac rssi=$rssi code=${cand.code} soc=${cand.soc}$detail")
                        emit(RadioEvent(name, mac, rssi, cand.soc, cand.code))
                    }
                    codeOnly != null -> {
                        // 租电/换电款(2026-12-09 实证):仅编号广播无电量,可绑定但显示"电量未知"
                        suspCount.incrementAndGet()
                        BatteryBleLog.w("RENT", "name=$name mac=$mac rssi=$rssi 仅编号广播(疑似换电款) code=$codeOnly$detail")
                        emit(RadioEvent(name, mac, rssi, soc = null, code = codeOnly))
                    }
                    BleBatteryParser.looksLikeBattery(name) -> {
                        suspCount.incrementAndGet()
                        BatteryBleLog.w("SUSP", "name=$name mac=$mac rssi=$rssi 疑似电池格式(未过严格解析)$detail")
                        emit(RadioEvent(name, mac, rssi))
                    }
                    else -> {
                        BatteryBleLog.i("ADV", "name=$name mac=$mac rssi=$rssi$detail")
                        emit(RadioEvent(name, mac, rssi))
                    }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                _scanning.value = false
                val msg = when (errorCode) { // 常量值见 ScanCallback 文档（1=已启动 2=注册失败 3=内部错误）
                    1 -> "扫描已在进行中"
                    2 -> "扫描注册失败，请重试"
                    3 -> "蓝牙内部错误，请重试"
                    else -> "扫描失败（代码 $errorCode）"
                }
                BatteryBleLog.e("SCAN_FAIL", "errorCode=$errorCode msg=$msg")
                _errors.tryEmit(msg)
            }
        }
        return try {
            // 内测期不过滤：全收广播（日志全量留存周边设备供离线分析），识别交给解析层。
            // BALANCED：系统约 1s 批量回调一次——电量广播本来更新就慢，低延迟模式只会刷屏费电
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .build()
            ad.bluetoothLeScanner?.startScan(null, settings, cb)
                ?: return "蓝牙未就绪，请开关一次系统蓝牙后重试"
            callback = cb
            advCount.set(0); battCount.set(0); suspCount.set(0); seenMacs.clear()
            _scanning.value = true
            BatteryBleLog.i("SCAN_START", "电池广播扫描已启动（无过滤，BALANCED）")
            null
        } catch (t: Throwable) {
            callback = null
            BatteryBleLog.e("SCAN_START", "异常 t=${t.message}")
            "扫描启动失败：${t.message ?: "未知错误"}"
        }
    }

    fun stop() {
        val cb = callback ?: return
        try {
            adapter()?.bluetoothLeScanner?.stopScan(cb)
        } catch (t: Throwable) {
            BatteryBleLog.w("SCAN_STOP", "停止异常 t=${t.message}")
        }
        callback = null
        _scanning.value = false
        BatteryBleLog.i(
            "SCAN_STOP",
            "扫描已停止 本次广播=${advCount.get()}条 设备=${seenMacs.size}台(去重) 电池命中=${battCount.get()} 疑似=${suspCount.get()}",
        )
    }

    private fun emit(ev: RadioEvent) {
        if (!_events.tryEmit(ev)) BatteryBleLog.w("EVENT", "事件流缓冲满，丢弃 mac=${ev.mac}")
    }

    /** 一条广播的全部可读字段（服务UUID/厂商数据/服务数据/发射功率/原始载荷），供离线协议分析。 */
    private fun advDetail(result: ScanResult): String {
        val rec = result.scanRecord ?: return ""
        val sb = StringBuilder()
        rec.serviceUuids?.takeIf { it.isNotEmpty() }?.let { svcs ->
            sb.append(" svc=").append(svcs.joinToString("/") { uuidShort(it) })
        }
        val mfr = rec.manufacturerSpecificData
        if (mfr != null) {
            for (i in 0 until mfr.size()) {
                sb.append(" mfr=0x").append("%04X".format(mfr.keyAt(i))).append(':')
                sb.append(mfr.valueAt(i)?.toHexString() ?: "")
            }
        }
        rec.serviceData?.forEach { (uuid, data) ->
            sb.append(" sd=").append(uuidShort(uuid)).append(':').append(data?.toHexString() ?: "")
        }
        if (result.txPower != Int.MIN_VALUE) sb.append(" tx=").append(result.txPower)
        rec.getBytes()?.takeIf { it.isNotEmpty() }?.let { sb.append(" raw=").append(it.toHexString()) }
        return sb.toString()
    }

    /** 标准 128 位 Base UUID 压缩为 16 位短写（0000fff0-…→FFF0），自定义 UUID 保留全串。 */
    private fun uuidShort(u: ParcelUuid): String {
        val s = u.uuid.toString()
        return if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb"))
            s.substring(4, 8).uppercase() else s
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02X".format(it) }
}
