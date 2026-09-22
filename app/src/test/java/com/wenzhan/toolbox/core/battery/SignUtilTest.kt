package com.wenzhan.toolbox.core.battery

import org.junit.Assert.assertEquals
import org.junit.Test

class SignUtilTest {

    @Test
    fun emptyBodySign() {
        // 2026-09-11 用户抓包: getBatteryList, body {}, requestBody 参与为空串
        val sign = SignUtil.buildSign(
            nonce = "OPl0OCxFLdUw",
            timestamp = "1789068197445",
            wireBody = "{}",
        )
        assertEquals("5360fa6038bb466268ae5dbde50740ce", sign)
    }

    @Test
    fun nonEmptyBodySignUsesMd5OfBody() {
        // 2026-09-05 抓包: banner/v2/list, body 非空, requestBody 为 body 的 md5
        val body = """{"baiduCity":"","showClient":3,"showLocation":8}"""
        val sign = SignUtil.buildSign(
            nonce = "Ofd9gE6wgZRw",
            timestamp = "1788544106601",
            wireBody = body,
        )
        assertEquals("3339a12380d656102cc11ea2318da6f8", sign)
    }

    @Test
    fun secondNonEmptyBodySample() {
        val body = """{"customerId":"9940081","pageIndex":1,"userType":1,"pageSize":10,"actions":[132,133,134]}"""
        val sign = SignUtil.buildSign(
            nonce = "IlqkP7kHYWnh",
            timestamp = "1788544106602",
            wireBody = body,
        )
        assertEquals("c179141b1ef43919b167bc0870180ac1", sign)
    }

    @Test
    fun nonceLengthAndAlphabet() {
        val n = SignUtil.randomNonce()
        assertEquals(12, n.length)
        assert(n.all { it.isLetterOrDigit() })
    }
}
