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

    // ---------- v0.8.x 充电模式（首页 F1 定稿） ----------

    /** 预计充满剩余分钟数（estimateFullTime 原始字段）；空/非数字/≤0 返回 null（不显示时刻）。 */
    fun estFullRemainMinutes(raw: String): Int? =
        raw.trim().toDoubleOrNull()?.toInt()?.takeIf { it > 0 }

    /** 预计充满时刻 "HH:mm" = 手机当前时间 + 剩余分钟；无有效剩余时间返回 null。 */
    fun estFullClock(raw: String, nowMillis: Long = System.currentTimeMillis()): String? {
        val m = estFullRemainMinutes(raw) ?: return null
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis + m * 60_000L }
        return String.format(
            java.util.Locale.US, "%02d:%02d",
            cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE),
        )
    }

    /** 剩余时长文案："1 小时 20 分" / "45 分"；无有效剩余时间返回 null。 */
    fun estFullRemainText(raw: String): String? {
        val m = estFullRemainMinutes(raw) ?: return null
        val h = m / 60
        val r = m % 60
        return when {
            h > 0 && r > 0 -> "$h 小时 $r 分"
            h > 0 -> "$h 小时"
            else -> "$r 分"
        }
    }

    /** 充电阶段：0=充电中 1=即将充满(涓流,≥95%) 2=已充满(100%)。 */
    fun chargePhase(pct: Int): Int = when {
        pct >= 100 -> 2
        pct >= 95 -> 1
        else -> 0
    }

    /** 功率数字字号(sp)：≥1000W 四位数降一档，防撑格（最大 83V×20A=1660W 已验证）。 */
    fun wattFontSizeSp(watts: Int): Float = if (watts >= 1000) 20f else 26f

    // ---------- 温度分级（全 App 统一口径） ----------

    /** 低温上限：低于 12°C 不建议 20A 大电流充电。 */
    const val TEMP_COLD_BELOW = 12.0
    /** 偏高起点。 */
    const val TEMP_WARN_FROM = 45.0
    /** 过高起点（红）。 */
    const val TEMP_BAD_FROM = 60.0

    enum class TempLevel { COLD, OK, WARN, BAD, UNKNOWN }

    /** 电芯温度分级：<12 低温(蓝) · 12–44 适宜(绿) · 45–59 偏高(黄) · ≥60 过高(红)。未知返回 UNKNOWN。 */
    fun tempLevel(tempC: Double?): TempLevel = when {
        tempC == null || tempC.isNaN() -> TempLevel.UNKNOWN
        tempC < TEMP_COLD_BELOW -> TempLevel.COLD
        tempC < TEMP_WARN_FROM -> TempLevel.OK
        tempC < TEMP_BAD_FROM -> TempLevel.WARN
        else -> TempLevel.BAD
    }
}
