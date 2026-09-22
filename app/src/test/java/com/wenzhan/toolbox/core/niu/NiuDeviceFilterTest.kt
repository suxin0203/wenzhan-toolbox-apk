package com.wenzhan.toolbox.core.niu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 小牛车机蓝牙名识别:真实名 "NIU Link 82D6"/"NIU Link+ E230",后缀随车不同,干扰设备须排除。 */
class NiuDeviceFilterTest {

    @Test
    fun 教程样机名命中() {
        assertTrue(NiuDeviceFilter.isNiuVehicle("NIU Link 82D6"))
        assertTrue(NiuDeviceFilter.isNiuVehicle("NIU Link+ E230"))
    }

    @Test
    fun 大小写与无空格变体命中() {
        assertTrue(NiuDeviceFilter.isNiuVehicle("niu link 82d6"))
        assertTrue(NiuDeviceFilter.isNiuVehicle("NIU Link+E230"))
        assertTrue(NiuDeviceFilter.isNiuVehicle("  NIU Link 82D6  "))
    }

    @Test
    fun 旧模块命名命中() {
        assertTrue(NiuDeviceFilter.isNiuVehicle("NIU-CMU-8866"))
        assertTrue(NiuDeviceFilter.isNiuVehicle("NIU 1234"))
    }

    @Test
    fun NIU在中间作为关键词也命中() {
        assertTrue(NiuDeviceFilter.isNiuVehicle("我的NIU Link"))
    }

    @Test
    fun 干扰设备排除() {
        // 教程扫描截图里真实出现过的邻居设备
        assertFalse(NiuDeviceFilter.isNiuVehicle("Mijia Scale S400 3034"))
        assertFalse(NiuDeviceFilter.isNiuVehicle("midea"))
        assertFalse(NiuDeviceFilter.isNiuVehicle("60V80"))
        assertFalse(NiuDeviceFilter.isNiuVehicle("03HPB0LJ0000ZTFA30002269"))
        assertFalse(NiuDeviceFilter.isNiuVehicle("eg_ac_hanging"))
    }

    @Test
    fun 空名排除() {
        assertFalse(NiuDeviceFilter.isNiuVehicle(null))
        assertFalse(NiuDeviceFilter.isNiuVehicle(""))
        assertFalse(NiuDeviceFilter.isNiuVehicle("   "))
    }
}
