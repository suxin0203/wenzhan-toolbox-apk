package com.wenzhan.toolbox.core.blebattery

import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * 蓝牙电显模块诊断日志（与 NiuBleLog 同构，独立存放避免混淆）。
 *
 * 内测期要求全量保存：扫描到的每条广播（含非电池设备名）、解析成功/失败、
 * 绑定操作、权限/蓝牙异常全部记录，用户导出后可离线回放分析。
 *
 * - 内存环形 4000 条 + 追加落盘 `ble_logs/ble_battery.log`（跨会话累计；init 时超 4MB 归档为 .old 防无限膨胀）
 * - 未 init 时仅记内存（纯 JVM 单测可用）
 */
object BatteryBleLog {

    private const val MAX = 4000
    private val buffer = ArrayDeque<String>(MAX)
    @Volatile private var dir: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.CHINA)

    fun init(logDir: File?) {
        dir = logDir?.apply { mkdirs() }
        // 落盘防无限膨胀：超 4MB 归档一代（.old）后重开，近期历史仍在、跨月不撑爆私有目录
        val f = dir?.let { File(it, "ble_battery.log") }
        if (f != null && f.exists() && f.length() > 4L * 1024 * 1024) {
            val old = File(dir, "ble_battery.log.old")
            if (old.exists()) old.delete()
            runCatching { f.renameTo(old) }
        }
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
            dir?.let { File(it, "ble_battery.log").appendText(line + "\n") }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun all(): List<String> = buffer.toList()

    @Synchronized
    fun clear() {
        buffer.clear()
        try {
            dir?.let { File(it, "ble_battery.log").delete() }
        } catch (_: Exception) {
        }
    }

    /** 完整导出：优先读落盘文件（跨会话累计），无文件退回内存。 */
    @Synchronized
    fun exportText(header: String = ""): String {
        val f = dir?.let { File(it, "ble_battery.log") }
        val body = if (f != null && f.exists()) f.readText() else all().joinToString("\n")
        return (if (header.isNotBlank()) "$header\n" else "") + body
    }
}
