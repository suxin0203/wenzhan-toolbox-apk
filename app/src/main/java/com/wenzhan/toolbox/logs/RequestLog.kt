package com.wenzhan.toolbox.logs

import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * 请求日志：内存环形 500 条 + 追加写文件。敏感字段（token/sign）只存前 8 位，由调用方负责截断。
 */
object RequestLog {

    private const val MAX = 500
    private val buffer = ArrayDeque<String>(MAX)
    @Volatile private var dir: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.CHINA)

    fun init(context: android.content.Context) {
        if (dir == null) dir = File(context.filesDir, "logs").apply { mkdirs() }
    }

    @Synchronized
    fun entry(message: String) {
        val line = "${fmt.format(Date())}  $message"
        buffer.addLast(line)
        while (buffer.size > MAX) buffer.removeFirst()
        try {
            dir?.let { File(it, "request.log").appendText(line + "\n") }
        } catch (_: Exception) { }
    }

    @Synchronized
    fun all(): List<String> = buffer.toList()

    @Synchronized
    fun clear() {
        buffer.clear()
        try { dir?.let { File(it, "request.log").delete() } } catch (_: Exception) { }
    }

    /** 完整导出：优先读落盘文件（跨会话累计），无文件时退回内存缓冲。 */
    @Synchronized
    fun exportText(): String {
        val f = dir?.let { File(it, "request.log") }
        return if (f != null && f.exists()) f.readText() else all().joinToString("\n")
    }
}
