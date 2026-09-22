package com.wenzhan.toolbox.core.niu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NiuBleLogTest {

    @Test
    fun 环形缓冲超限淘汰旧条目() {
        NiuBleLog.clear()
        NiuBleLog.init(null)
        repeat(2000) { NiuBleLog.i("E$it") }
        assertTrue(NiuBleLog.entryCount() <= 1500)
        val all = NiuBleLog.all()
        assertTrue(all.last().contains("E1999"))
    }

    @Test
    fun 分级与详情格式() {
        NiuBleLog.clear()
        NiuBleLog.init(null)
        NiuBleLog.i("CONN_START", "addr=AA name=NIU Link 82D6")
        NiuBleLog.e("WRITE_FAIL", "err=timeout")
        val all = NiuBleLog.all()
        assertTrue(all[0].contains("[I] CONN_START | addr=AA"))
        assertTrue(all[1].contains("[E] WRITE_FAIL | err=timeout"))
    }

    @Test
    fun 落盘导出带文件头() {
        val tmp = File.createTempFile("niulog", "dir")
        tmp.delete(); tmp.mkdirs()
        NiuBleLog.clear()
        NiuBleLog.init(tmp)
        NiuBleLog.i("TEST_ENTRY", "v1")
        val text = NiuBleLog.exportText("HEADER v0.3.1")
        assertTrue(text.startsWith("HEADER v0.3.1"))
        assertTrue(text.contains("TEST_ENTRY | v1"))
        NiuBleLog.clear()
        tmp.deleteRecursively()
    }

    @Test
    fun clear_同时清内存与文件() {
        val tmp = File.createTempFile("niulog2", "dir")
        tmp.delete(); tmp.mkdirs()
        NiuBleLog.init(tmp)
        NiuBleLog.i("WILL_BE_CLEARED")
        NiuBleLog.clear()
        assertEquals(0, NiuBleLog.entryCount())
        tmp.deleteRecursively()
    }
}
