package com.wenzhan.toolbox.core.battery

import com.wenzhan.toolbox.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/**
 * 会员短信登录客户端（member.zhizukj.com）。
 * 签名公式从小程序 signatureMember（vendor.js 模块 9543）还原：
 *   sign = sha1(MEMBER_SECRET_KEY + MEMBER_APP_KEY + nonce + time + clientId)
 * 请求结构：
 *   POST /smsCode?appKey={time}&mobile=..&channel=39&time={time}
 *   POST /smsLogin?appKey={time}&mobile=..&smsCode=..&channel=39&time={time}
 *   headers: appKey={APP_KEY}, sign, nonce, time, clientId, Content-Type: application/json
 *   body: {"appKey":{time},"mobile":"..","smsCode":".."(仅登录),"channel":39,"time":{time}}
 */
class MemberClient {

    data class MemberResponse(
        val success: Boolean,
        val token: String?,
        val customerId: String?,
        val message: String?,
    )

    fun getSmsCode(mobile: String): MemberResponse = call("/smsCode", mobile, null)

    fun smsLogin(mobile: String, smsCode: String): MemberResponse = call("/smsLogin", mobile, smsCode)

    private fun call(path: String, mobile: String, smsCode: String?): MemberResponse {
        val time = System.currentTimeMillis()
        val nonce = (1_000_000_000L..8_888_888_887L).random().toString()
        val clientId = UUID.randomUUID().toString()
        val sign = sha1Hex(MEMBER_SECRET_KEY + MEMBER_APP_KEY + nonce + time + clientId)

        val query = "appKey=$time&mobile=$mobile" +
            (if (smsCode != null) "&smsCode=$smsCode" else "") +
            "&channel=39&time=$time"
        val body = buildString {
            append("{\"appKey\":$time,\"mobile\":\"$mobile\"")
            if (smsCode != null) append(",\"smsCode\":\"$smsCode\"")
            append(",\"channel\":39,\"time\":$time}")
        }
        return try {
            val conn = URL(LOGIN_URL + path + "?" + query).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("appKey", MEMBER_APP_KEY)
            conn.setRequestProperty("sign", sign)
            conn.setRequestProperty("nonce", nonce)
            conn.setRequestProperty("time", time.toString())
            conn.setRequestProperty("clientId", clientId)
            conn.setRequestProperty("Accept", "*/*")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            parse(text)
        } catch (t: Throwable) {
            MemberResponse(false, null, null, t.message ?: "网络异常")
        }
    }

    private fun parse(text: String): MemberResponse {
        return try {
            val obj = org.json.JSONObject(text)
            val success = obj.optBoolean("success", false) || obj.optInt("status", 0) == 200
            val data = obj.optJSONObject("data")
            MemberResponse(
                success = success,
                token = data?.optString("token")?.takeIf { it.isNotEmpty() },
                customerId = data?.optString("customerId")?.takeIf { it.isNotEmpty() },
                message = obj.optString("msg", obj.optString("message", "")),
            )
        } catch (_: Throwable) {
            MemberResponse(false, null, null, "响应解析失败")
        }
    }

    companion object {
        const val LOGIN_URL = "https://member.zhizukj.com"

        // 接口签名密钥：出于合规考虑不随源码分发（开源准备）。
        // 构建时从 local.properties 注入：wz.memberSecret / wz.memberAppKey（或同名环境变量）。
        // 未配置时为空串，联网查询功能将提示不可用，其余功能不受影响。
        val MEMBER_SECRET_KEY: String = BuildConfig.WZ_MEMBER_SECRET
        val MEMBER_APP_KEY: String = BuildConfig.WZ_MEMBER_APP_KEY

        fun sha1Hex(s: String): String =
            MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
