package com.wenzhan.toolbox.core.battery

import java.security.MessageDigest

/**
 * 网关请求签名（从小程序 vendor.js 模块 9543/3181/9816/8573 还原）。
 *
 * sign = md5(SALT + sha1("nonce=..&platformId=3&requestBody=" + bodyPart + "&timestamp=.." + "&salt=" + SALT))
 * 其中 bodyPart：body 为 "{}"（空对象）时是空串，否则是 body 原文的 md5。
 */
object SignUtil {

    const val SIGN_SALT = "v9HSUX9mn7jK3tYwprt47qzI"
    const val PLATFORM_ID = "3"
    const val APP_ID = "16"

    fun md5Hex(s: String): String =
        hex(MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8)))

    fun sha1Hex(s: String): String =
        hex(MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)))

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    /** wireBody: 实际发送的 JSON 字符串（空对象固定为 "{}"）。 */
    fun buildSign(nonce: String, timestamp: String, wireBody: String, platformId: String = PLATFORM_ID): String {
        val signData = if (wireBody == "{}") "" else wireBody
        val h = "nonce=$nonce" +
            "&platformId=$platformId" +
            "&requestBody=${if (signData.isEmpty()) "" else md5Hex(signData)}" +
            "&timestamp=$timestamp" +
            "&salt=$SIGN_SALT"
        return md5Hex(SIGN_SALT + sha1Hex(h))
    }

    fun randomNonce(length: Int = 12): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        return buildString {
            repeat(length) { append(chars[(Math.random() * chars.length).toInt()]) }
        }
    }
}
