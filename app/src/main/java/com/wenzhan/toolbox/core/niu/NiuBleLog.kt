package com.wenzhan.toolbox.core.niu

import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * 小牛蓝牙模块专用诊断日志(独立于网络域的 RequestLog,保持高内聚)。
 *
 * - 内存环形 [MAX] 条 + 追加落盘 `logs/niu_ble.log`(跨会话累计,导出时优先读文件)
 * - 三级:II=信息 WW=警告 EE=错误;每条带事件类别 + 详情
 * - 线程安全(@Synchronized);未调用 [init] 时仅记内存(纯 JVM 单测可用)
 *
 * 里程碑2 真机接入时,RealBleClient 的扫描回调/连接回调/写入结果必须走同一套日志,
 * 保证导出文件能看到完整时间线。
 */
object NiuBleLog {

    private const val MAX = 1500
    private val buffer = ArrayDeque<String>(MAX)
    @Volatile private var dir: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.CHINA)

    /** 传入日志目录(如 context.filesDir/logs);传 null 则只记内存。 */
    fun init(logDir: File?) {
        dir = logDir?.apply { mkdirs() }
    }

    fun i(event: String, detail: String = "") = log("I", event, detail)
    fun w(event: String, detail: String = "") = log("W", event, detail)
    fun e(event: String, detail: String = "") = log("E", event, detail)

    @Synchronized
    private fun log(level: String, event: String, detail: String) {
        val line = buildString {
            append(fmt.format(Date()))
            append(" [").append(level).append("] ").append(event)
            if (detail.isNotBlank()) append(" | ").append(detail)
        }
        buffer.addLast(line)
        while (buffer.size > MAX) buffer.removeFirst()
        try {
            dir?.let { File(it, "niu_ble.log").appendText(line + "\n") }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun all(): List<String> = buffer.toList()

    @Synchronized
    fun entryCount(): Int = buffer.size

    @Synchronized
    fun clear() {
        buffer.clear()
        try {
            dir?.let { File(it, "niu_ble.log").delete() }
        } catch (_: Exception) {
        }
    }

    /** 完整导出:优先读落盘文件(跨会话累计),无文件时退回内存缓冲。[header] 写在文件头(版本/导出时间)。 */
    @Synchronized
    fun exportText(header: String = ""): String {
        val f = dir?.let { File(it, "niu_ble.log") }
        val body = if (f != null && f.exists()) f.readText() else all().joinToString("\n")
        return (if (header.isNotBlank()) "$header\n" else "") + body
    }
}
