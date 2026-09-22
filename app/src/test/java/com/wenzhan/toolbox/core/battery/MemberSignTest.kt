package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

/** 短信登录签名：与 2026-09-05 两条真实抓包向量核对。 */
class MemberSignTest {

    @Test
    fun smsCodeSign() {
        val sign = MemberClient.sha1Hex(
            MemberClient.MEMBER_SECRET_KEY + MemberClient.MEMBER_APP_KEY +
                "4482682873" + "1788544090587" + "c1d0992e-af70-4957-aafc-c0073f168d91"
        )
        assertEquals("[REMOVED]", sign)
    }

    @Test
    fun smsLoginSign() {
        val sign = MemberClient.sha1Hex(
            MemberClient.MEMBER_SECRET_KEY + MemberClient.MEMBER_APP_KEY +
                "7646597540" + "1788544106029" + "d6fc3e8f-9460-41f9-a7ae-b9136bc3bdbc"
        )
        assertEquals("[REMOVED]", sign)
    }
}
