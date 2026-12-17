package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 短信登录签名算法回归测试（脱敏版）：全部使用演示向量，
 * 验证 sha1Hex 的拼接顺序（SECRET + APP_KEY + nonce + time + clientId）不回归。
 * 与真实抓包向量核对的历史版本已按开源脱敏要求移除。
 */
class MemberSignTest {

    private val DEMO_SECRET = "DEMO_SECRET_KEY_0001"
    private val DEMO_APP_KEY = "DEMO_APP_KEY_0002"

    @Test
    fun smsCodeSign_demoVector() {
        val sign = MemberClient.sha1Hex(
            DEMO_SECRET + DEMO_APP_KEY +
                "1234567890" + "1700000000000" + "00000000-0000-0000-0000-000000000000"
        )
        assertEquals("16d3465ab98b10c2efec047b81fe0cdfca28a4d2", sign)
    }

    @Test
    fun smsLoginSign_demoVector() {
        val sign = MemberClient.sha1Hex(
            DEMO_SECRET + DEMO_APP_KEY +
                "13800000000" + "1700000001234" + "11111111-1111-1111-1111-111111111111"
        )
        assertEquals("a690a30e87ccfe4e323449ca5781ffd29b6f9722", sign)
    }
}
