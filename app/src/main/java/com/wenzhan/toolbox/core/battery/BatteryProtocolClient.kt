package com.wenzhan.toolbox.core.battery

import com.wenzhan.toolbox.logs.RequestLog
import java.net.HttpURLConnection
import java.net.URL

/**
 * 网关协议客户端（HttpURLConnection，零第三方依赖）。
 * 覆盖：签名头、AES-GCM 响应解密（et:1）、4001/3 失效判定、请求日志。
 */
class BatteryProtocolClient(private val tokenProvider: () -> String) {

    data class ApiResponse(
        val httpCode: Int,
        val success: Boolean,
        val expired: Boolean,
        val code: String?,
        val message: String?,
        val body: String,
        val decrypted: Boolean,
        val durationMs: Long,
        val signPrefix: String,
    )

    fun batteryDetail(batterySn: String): ApiResponse =
        post(PATH_DETAIL, """{"batterySn":"$batterySn"}""")

    fun getBatteryList(): ApiResponse = post(PATH_BATTERY_LIST, "{}")

    /** 电池规格（限流档位/上限/MOS 开关可见性等） */
    fun getBatterySpec(batterySn: String): ApiResponse =
        post(PATH_BATTERY_SPEC, """{"batteryIds":["$batterySn"]}""")

    // ---- v0.8.0 电池控制四件套（云端通道，与小程序当前版本一致；sign=每电池 customerBatterySign，可空）----

    /** MOS 放电开关：taskType 3=关闭 / 4=开启，返回 data.id 供轮询 */
    fun mosAddTask(batterySn: String, open: Boolean, sign: String?): ApiResponse =
        post(
            PATH_CONTROL_ADD,
            """{"taskType":${if (open) 4 else 3},"batterySn":"$batterySn","remark":"${if (open) "开启MOS放电" else "关闭MOS放电"}"}""",
            extraHeaders = sign?.takeIf { it.isNotBlank() }?.let { mapOf("customerBatterySign" to it) } ?: emptyMap(),
        )

    /** 进行中的控制任务（恢复开关处理中状态用） */
    fun mosOngoingTask(batterySn: String, sign: String?): ApiResponse =
        post(PATH_CONTROL_ONGOING, """{"batterySn":"$batterySn"}""", signHeaders(sign))

    /** 控制任务详情轮询：status 5=成功，3/4=失败（failMsg），其余继续轮 */
    fun mosTaskDetail(taskId: Long, sign: String?): ApiResponse =
        post(PATH_CONTROL_DETAIL, """{"id":$taskId}""", signHeaders(sign))

    /** 充电限流设置（安培整数） */
    fun setChargeCurrent(batterySn: String, current: Int, sign: String?): ApiResponse =
        post(PATH_SET_CHARGE_CURRENT, """{"batteryId":"$batterySn","current":$current}""", signHeaders(sign))

    /** 读当前充电限流（data.chargeCurrent） */
    fun getChargeCurrent(batterySn: String, sign: String?): ApiResponse =
        post(PATH_GET_CHARGE_CURRENT, """{"batteryId":"$batterySn"}""", signHeaders(sign))

    /** 鸣笛寻电池 */
    fun whistle(batterySn: String, sign: String?): ApiResponse =
        post(PATH_WHISTLE, """{"batteryId":"$batterySn"}""", signHeaders(sign))

    private fun signHeaders(sign: String?): Map<String, String> =
        sign?.takeIf { it.isNotBlank() }?.let { mapOf("customerBatterySign" to it) } ?: emptyMap()

    fun post(path: String, wireBody: String, extraHeaders: Map<String, String> = emptyMap()): ApiResponse {
        val nonce = SignUtil.randomNonce()
        val timestamp = System.currentTimeMillis().toString()
        val sign = SignUtil.buildSign(nonce, timestamp, wireBody)
        val started = System.currentTimeMillis()
        var httpCode = 0
        var etHeader: String? = null
        var bodyText = ""
        try {
            val conn = URL(BASE_URL + path).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Content-Length", wireBody.toByteArray(Charsets.UTF_8).size.toString())
            conn.setRequestProperty("appId", SignUtil.APP_ID)
            conn.setRequestProperty("platformId", SignUtil.PLATFORM_ID)
            conn.setRequestProperty("timestamp", timestamp)
            conn.setRequestProperty("nonce", nonce)
            conn.setRequestProperty("sign", sign)
            conn.setRequestProperty("et", "")
            conn.setRequestProperty("token", tokenProvider())
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Referer", REFERER)
            conn.setRequestProperty("Accept", "*/*")
            extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(wireBody.toByteArray(Charsets.UTF_8)) }
            httpCode = conn.responseCode
            etHeader = conn.headerFields["et"]?.firstOrNull()
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            var decrypted = false
            if (etHeader == "1") {
                try {
                    bodyText = BatteryCrypto.decryptBody(bodyText)
                    decrypted = true
                } catch (t: Throwable) {
                    RequestLog.entry("解密失败 path=$path err=${t.message}")
                }
            }
            val code = REGEX_CODE.find(bodyText)?.groupValues?.get(1)
            val success = bodyText.contains("\"success\":true") || code == "0" || code == "200"
            val expired = code in EXPIRED_CODES
            val message = REGEX_MESSAGE.find(bodyText)?.groupValues?.get(1)
            val duration = System.currentTimeMillis() - started
            RequestLog.entry(
                "POST $path http=$httpCode code=${code ?: "-"} ${duration}ms et=$etHeader " +
                    "sign=${sign.take(8)}… token=${tokenProvider().take(8)}… ${if (decrypted) "已解密" else ""}"
            )
            return ApiResponse(httpCode, success, expired, code, message, bodyText, decrypted, duration, sign.take(8))
        } catch (t: Throwable) {
            RequestLog.entry("POST $path 异常: ${t.javaClass.simpleName} ${t.message}")
            return ApiResponse(httpCode, false, false, null, t.message, bodyText, false, System.currentTimeMillis() - started, sign.take(8))
        }
    }

    data class Snapshot(
        val volume: Int,
        val voltage: String,
        val current: String,
        val soh: String,
        val cycle: String,
        val temp: String,
        val capacity: String,
        val chargePower: String,
        val estimateFull: String,
        val reportTime: Long,
        val lng: Double?,
        val lat: Double?,
        val cells: List<Int>,
        val diffMv: Int,
        val typeName: String,
        val mosSwitch: Int? = null, // 0=关闭 1=开启（放电开关状态，缺字段为 null）
    )

    /** 解析详情接口返回的 data 字段（宽松取值，缺字段给默认）。 */
    fun parseSnapshot(body: String): Snapshot? {
        return try {
            val obj = org.json.JSONObject(body)
            if (!obj.optBoolean("success", false)) return null
            val d = obj.getJSONObject("data")
            val cells = runCatching {
                val arr = org.json.JSONArray(d.optString("singleVoltage", "[]"))
                (0 until arr.length()).map { arr.getInt(it) }
            }.getOrDefault(emptyList())
            Snapshot(
                volume = d.optString("volume", "0").toIntOrNull() ?: 0,
                voltage = d.optString("batteryVoltage", "-"),
                current = d.optString("batteryCurrent", "-"),
                soh = d.optString("batterySoh", "-"),
                cycle = d.optString("cycleNum", "-"),
                temp = d.optString("tempe", "-"),
                capacity = d.optString("remainingCapacity", "-"),
                chargePower = d.optString("chargePower", "-"),
                estimateFull = d.optString("estimateFullTime", "-"),
                reportTime = d.optLong("reportTime", 0L),
                lng = if (d.has("lng")) d.optDouble("lng") else null,
                lat = if (d.has("lat")) d.optDouble("lat") else null,
                cells = cells,
                diffMv = if (cells.size >= 2) cells.max() - cells.min() else 0,
                typeName = d.optString("batteryTypeName", ""),
                // v0.8.0 语义修正（源码实证 home/index.js 945-951）：mosSwitchStatus 0 或 1 都=开（归并），
                // ≥2 才=关（放电限制中）；字段缺失/null 时保持原值不更新（UI 侧守卫），严禁按 1==开 直读。
                mosSwitch = when (d.optInt("mosSwitchStatus", -1)) {
                    0, 1 -> 1          // 0/1 归并为开
                    in 2..Int.MAX_VALUE -> 0 // ≥2 = 关(放电限制中)
                    else -> null       // 字段缺失:保持原值
                },
            )
        } catch (_: Throwable) {
            null
        }
    }

    /** 从接口响应里提取 customerBatterySign（控制类请求头用，缺字段返回 null）。 */
    fun parseCustomerBatterySign(body: String): String? = runCatching {
        val obj = org.json.JSONObject(body)
        val d = obj.optJSONObject("data") ?: return@runCatching null
        d.optString("customerBatterySign").takeIf { it.isNotEmpty() }
    }.getOrNull()

    companion object {
        const val BASE_URL = "https://gateway-h5.zhizukj.com"
        const val PATH_BATTERY_LIST = "/trade-mall/biz/public/battery/getBatteryList"
        const val PATH_BATTERY_SPEC = "/trade-mall/biz/public/battery/getBatterySpec"
        const val PATH_DETAIL = "/device-iot/zhizukjprivate/h5/battery/detail"
        const val PATH_BINDING = "/trade-mall/biz/public/battery/batteryBinding"
        const val PATH_CONTROL_ADD = "/batteryApi/bus/public/batteryControl/addTask"
        const val PATH_CONTROL_ONGOING = "/batteryApi/bus/public/batteryControl/getOngoingTask"
        const val PATH_CONTROL_DETAIL = "/batteryApi/bus/public/batteryControl/detail"
        const val PATH_SET_CHARGE_CURRENT = "/device-iot/zhizukjprivate/h5/battery/setChargeCurrent"
        const val PATH_GET_CHARGE_CURRENT = "/device-iot/zhizukjprivate/h5/battery/getChargeCurrent"
        const val PATH_WHISTLE = "/device-iot/zhizukjprivate/h5/battery/whistle"

        /** 失效码（小程序同款）：4001 / 3 */
        val EXPIRED_CODES = setOf("4001", "3")
        private val REGEX_CODE = Regex("\"code\"\\s*:\\s*\"?([^,\"}]+)\"?")
        private val REGEX_MESSAGE = Regex("\"(?:message|msg)\"\\s*:\\s*\"([^\"]*)\"")

        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Safari/537.36 " +
                "MicroMessenger/7.0.20.1781(0x6700143B) NetType/WIFI MiniProgramEnv/Windows WindowsWechat/WMPF " +
                "WindowsWechat(0x63090a13) UnifiedPCWindowsWechat(0xf2541d41) XWEB/25560"
        private const val REFERER = "https://servicewechat.com/wxe9c616a9bb17c758/21/page-frame.html"
    }
}
