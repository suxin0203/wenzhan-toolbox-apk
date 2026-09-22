package com.wenzhan.toolbox.core.battery

import kotlin.math.ceil

/**
 * 电池数据展示换算——公式全部来自官方小程序源码（pages/home/index.js），禁止自行猜测：
 * - 温度: tempeArr[0] - 40 （"63,64" → 23°C）；MOS 温度同偏移
 * - 电压: ceil(batteryVoltage / 100) （8100 → 81V）
 * - 剩余容量: ceil(remainingCapacity / 100) （4234 → 43Ah）
 * - 电流: (batteryCurrent - 6000) / 100 （6000 → 0A，6000 是传感器零点）
 * - 充电功率(W): 电流A × 电压V
 */
object BatteryFormat {

    fun tempC(tempeRaw: String): String {
        val first = tempeRaw.split(",").firstOrNull()?.trim()?.toDoubleOrNull() ?: return "--"
        return (first - 40).toInt().coerceAtLeast(0).toString()
    }

    fun voltageV(raw: String): String {
        val v = raw.toDoubleOrNull() ?: return "--"
        return ceil(v / 100).toInt().toString()
    }

    fun capacityAh(raw: String): String {
        val v = raw.toDoubleOrNull() ?: return "--"
        return ceil(v / 100).toInt().toString()
    }

    fun currentANum(raw: String): Double {
        val v = raw.toDoubleOrNull() ?: return Double.NaN
        return (v - 6000) / 100
    }

    fun currentA(raw: String): String {
        val a = currentANum(raw)
        if (a.isNaN()) return "--"
        return if (a == a.toInt().toDouble()) a.toInt().toString() else String.format("%.2f", a)
    }

    /** 充电功率（W），无电流时为 0。 */
    fun chargeWatt(currentRaw: String, voltageRaw: String): String {
        val a = currentANum(currentRaw)
        val v = voltageV(voltageRaw).toDoubleOrNull() ?: return "--"
        if (a.isNaN()) return "--"
        return (a * v).toInt().toString()
    }

    /** 定位坐标：统一 6 位小数（GPS 标准精度，可直接粘贴到地图）。 */
    fun coordText(lng: Double, lat: Double): String =
        String.format(java.util.Locale.US, "%.6f, %.6f", lng, lat)
}
