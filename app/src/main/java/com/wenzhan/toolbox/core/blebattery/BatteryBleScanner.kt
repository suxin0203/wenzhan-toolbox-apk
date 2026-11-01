package com.wenzhan.toolbox.core.blebattery

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.wenzhan.toolbox.core.niu.NiuBleLog
import kotlinx.coroutines.flow.SharedFlow

/**
 * 电池广播扫描器：只扫描解析，不建立连接（协议即设备名）。
 *
 * 设计取舍：
 * - 不按 0xFFF0 服务 UUID 过滤：内测期需要看到周边全部广播名以验证格式假设，
 *   过滤交给解析层（extractCandidate/parseBattery），全量日志佐证
 * - 前台 LOW_LATENCY：电量广播间隔几百 ms，低延迟模式抓得最全；内测页面用完即停
 * - 所有系统回调异常（权限撤销/蓝牙半路关闭）转成用户可读错误，不抛出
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
            NiuBleLog.e("PERMISSION", "start rejected: 权限不足")
            return msg
        }
        val ad = adapter() ?: run {
            NiuBleLog.e("ADAPTER", "设备无蓝牙适配器")
            return "该设备不支持蓝牙"
        }
        if (!ad.isEnabled) {
            NiuBleLog.w("BLUETOOTH", "蓝牙未开启")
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
                NiuBleLog.i("ADV", "name=$name mac=$mac rssi=$rssi")
                val cand = BleBatteryParser.extractCandidate(name)
                val ev = if (cand != null) {
                    NiuBleLog.i("PARSE", "电池广播 code=${cand.code} soc=${cand.soc} mac=$mac")
                    RadioEvent(name, mac, rssi, cand.soc, cand.code)
                } else {
                    if (!name.isNullOrBlank()) NiuBleLog.i("SKIP", "非电池格式 name=$name mac=$mac")
                    RadioEvent(name, mac, rssi)
                }
                if (!_events.tryEmit(ev)) NiuBleLog.w("EVENT", "事件流缓冲满，丢弃 mac=$mac")
            }

            override fun onScanFailed(errorCode: Int) {
                _scanning.value = false
                val msg = when (errorCode) { // 常量值见 ScanCallback 文档（1=已启动 2=注册失败 3=内部错误）
                    1 -> "扫描已在进行中"
                    2 -> "扫描注册失败，请重试"
                    3 -> "蓝牙内部错误，请重试"
                    else -> "扫描失败（代码 $errorCode）"
                }
                NiuBleLog.e("SCAN_FAIL", "errorCode=$errorCode msg=$msg")
                _errors.tryEmit(msg)
            }
        }
        return try {
            // 内测期不过滤：全收广播（日志全量留存周边设备名供离线分析），识别交给解析层。
            // BALANCED：系统约 1s 批量回调一次——电量广播本来更新就慢，低延迟模式只会刷屏费电
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .build()
            ad.bluetoothLeScanner?.startScan(null, settings, cb)
                ?: return "蓝牙未就绪，请开关一次系统蓝牙后重试"
            callback = cb
            _scanning.value = true
            NiuBleLog.i("SCAN_START", "电池广播扫描已启动（无过滤）")
            null
        } catch (t: Throwable) {
            callback = null
            NiuBleLog.e("SCAN_START", "异常 t=${t.message}")
            "扫描启动失败：${t.message ?: "未知错误"}"
        }
    }

    fun stop() {
        val cb = callback ?: return
        try {
            adapter()?.bluetoothLeScanner?.stopScan(cb)
        } catch (t: Throwable) {
            NiuBleLog.w("SCAN_STOP", "停止异常 t=${t.message}")
        }
        callback = null
        _scanning.value = false
        NiuBleLog.i("SCAN_STOP", "扫描已停止")
    }
}
