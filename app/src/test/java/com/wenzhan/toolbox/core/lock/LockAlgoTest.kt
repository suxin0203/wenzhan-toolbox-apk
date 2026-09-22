package com.wenzhan.toolbox.core.lock

import org.junit.Assert.assertEquals
import org.junit.Test

class LockAlgoTest {

    @Test
    fun vector1_default() {
        // 门锁算法验证.js: manager 123456, previousIndex 0, random 234 -> nextIndex 1
        val r = LockAlgo.generate("123456", nextIndex = 1, random = 234)
        assertEquals("10123411", r.plain)
        assertEquals("12345600", r.key)
        assertEquals("36023611", r.password)
    }

    @Test
    fun vector2_index98to99() {
        val r = LockAlgo.generate("12345678", nextIndex = 99, random = 999)
        assertEquals("19999946", r.plain)
        assertEquals("11819962", r.password)
    }

    @Test
    fun vector3_index99wrapTo0() {
        // 99 -> 0 回环
        val r = LockAlgo.generate("000000", nextIndex = 0, random = 0)
        assertEquals("10000001", r.plain)
        assertEquals("10000001", r.password)
    }

    @Test
    fun vector4_realHistory() {
        val r = LockAlgo.generate("036495", nextIndex = 1, random = 377)
        assertEquals("19931219", r.password)
    }

    @Test(expected = IllegalArgumentException::class)
    fun indexOutOfRangeRejected() {
        LockAlgo.generate("123456", nextIndex = 100, random = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun badManagerPasswordRejected() {
        LockAlgo.generate("12345", nextIndex = 1, random = 1)
    }
}
