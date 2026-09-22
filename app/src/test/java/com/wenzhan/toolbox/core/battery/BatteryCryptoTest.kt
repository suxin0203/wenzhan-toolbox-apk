package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryCryptoTest {

    @Test
    fun decryptCapturedBannerResponse() {
        // 2026-09-05 抓包: banner/v2/list 响应 (et:1)
        val b64 = "jS81FU5Ai9+dZm4cCNidy7OygrTEgXUvWdPTDSrYadstaZIZ9TXODyRut7hs+mUop" +
            "3QX2ze9PvkZhbEtZrV+aHLaRIsIoi55MkaJ1FzBaPIImdKcuPt9tf8="
        val plain = BatteryCrypto.decryptBody(b64)
        assertTrue("解密结果应为 JSON: $plain", plain.trimStart().startsWith("{"))
        assertTrue(plain.contains("code"))
    }

    @Test
    fun roundTrip() {
        val original = """{"code":"0","data":{"volume":"73"}}"""
        val encrypted = BatteryCrypto.encryptBody(original)
        assertEquals(original, BatteryCrypto.decryptBody(encrypted))
    }
}
