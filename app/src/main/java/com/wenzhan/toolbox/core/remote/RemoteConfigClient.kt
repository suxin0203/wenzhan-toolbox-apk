package com.wenzhan.toolbox.core.remote

import java.net.HttpURLConnection
import java.net.URL

/**
 * 远程配置客户端：从托管 URL 拉取 JSON 并容错解析。
 * 设计文档：文档/远程控制配置设计.md
 * 超时加长（15s/20s）：mock 平台响应可能偏慢，避免获取不到配置。
 */
object RemoteConfigClient {

    // 正式地址：mock 平台（远程控制入口）
    const val CONFIG_URL =
        "https://mock.presstime.cn/mock/668d6511cb2f4f1158f6063b/example/wztools"
    const val CONNECT_TIMEOUT = 15_000
    const val READ_TIMEOUT = 20_000

    data class UpdateInfo(
        val versionName: String = "",
        val forceUpdate: Boolean = false,
        val downloadUrl: String = "",
        val updateLog: String = "",
    )

    data class PopupInfo(
        val enabled: Boolean = false,
        val id: String = "",
        val title: String = "",
        val content: String = "",
        val buttonText: String = "知道了",
        val once: Boolean = true,
    )

    data class RemoteConfig(
        val appEnabled: Boolean = true,
        val disabledMessage: String = "",
        val update: UpdateInfo? = null,
        val popup: PopupInfo? = null,
    )

    /** 同步拉取原始 JSON（调用方放后台线程），失败返回 null。 */
    fun effectiveUrl(): String =
        com.wenzhan.toolbox.data.AppStore.configUrl.ifBlank { CONFIG_URL }

    fun fetchRaw(url: String = effectiveUrl()): String? = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = CONNECT_TIMEOUT
        conn.readTimeout = READ_TIMEOUT
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        if (conn.responseCode in 200..299)
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        else null
    } catch (t: Throwable) {
        null
    }

    /** 容错解析：任何字段缺失/类型不符都落默认值，整段非法返回 null。 */
    fun parse(json: String): RemoteConfig? = try {
        val o = org.json.JSONObject(json)
        val u = o.optJSONObject("update")
        val p = o.optJSONObject("popup")
        RemoteConfig(
            appEnabled = o.optBoolean("appEnabled", true),
            disabledMessage = o.optString("disabledMessage", ""),
            update = u?.let {
                UpdateInfo(
                    versionName = it.optString("versionName", ""),
                    forceUpdate = it.optBoolean("forceUpdate", false),
                    downloadUrl = it.optString("downloadUrl", ""),
                    updateLog = it.optString("updateLog", ""),
                )
            },
            popup = p?.let {
                PopupInfo(
                    enabled = it.optBoolean("enabled", false),
                    id = it.optString("id", ""),
                    title = it.optString("title", ""),
                    content = it.optString("content", ""),
                    buttonText = it.optString("buttonText", "知道了"),
                    once = it.optBoolean("once", true),
                )
            },
        )
    } catch (t: Throwable) {
        null
    }

    /** 升级判定：远程版本名大于本地才提示（语义化比较：按 '.' 分段数字比，段数不齐补 0，解析不了的段按 0）。 */
    fun shouldUpgrade(remoteVersionName: String, localVersionName: String): Boolean {
        fun segs(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split('.').map { s -> s.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = segs(remoteVersionName)
        val b = segs(localVersionName)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** 序列化单个 update 对象(强更持久化用,断网时据此继续弹)。 */
    fun UpdateInfo.toJsonString(): String =
        org.json.JSONObject().apply {
            put("versionName", versionName)
            put("forceUpdate", forceUpdate)
            put("downloadUrl", downloadUrl)
            put("updateLog", updateLog)
        }.toString()

    /** 从持久化的 update JSON 恢复(容错,失败返回 null)。 */
    fun parseUpdate(json: String): UpdateInfo? = try {
        val o = org.json.JSONObject(json)
        UpdateInfo(
            versionName = o.optString("versionName", ""),
            forceUpdate = o.optBoolean("forceUpdate", true),
            downloadUrl = o.optString("downloadUrl", ""),
            updateLog = o.optString("updateLog", ""),
        ).takeIf { it.versionName.isNotEmpty() }
    } catch (t: Throwable) {
        null
    }
}
