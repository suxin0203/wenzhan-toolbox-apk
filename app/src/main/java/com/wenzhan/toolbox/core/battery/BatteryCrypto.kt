package com.wenzhan.toolbox.core.battery

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 网关 AES-128-GCM 加解密（小程序 vendor.js 模块 7568）。
 *
 * 密文格式：base64( iv(12B) ‖ cipher ‖ tag(16B) )，key = base64decode(SECRET_KEY)。
 * 响应头 et:1 时 body 为该密文。
 */
object BatteryCrypto {

    private const val SECRET_KEY_B64 = "41FOSmt222xHf4N3XXeV2o=="
    private val KEY: ByteArray = Base64.getDecoder().decode(SECRET_KEY_B64)
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    fun decryptBody(b64: String): String {
        val raw = Base64.getDecoder().decode(b64)
        require(raw.size > IV_LEN + 16) { "密文长度不正确" }
        val iv = raw.copyOfRange(0, IV_LEN)
        // 注意: Java 的 GCM 解密要求 tag 拼接在密文尾部一起传入（与 Node crypto 拆 tag 的写法不同）
        val data = raw.copyOfRange(IV_LEN, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(KEY, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(ByteArray(0))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    fun encryptBody(plain: String, iv: ByteArray = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(KEY, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(ByteArray(0))
        val out = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv + out)
    }
}
