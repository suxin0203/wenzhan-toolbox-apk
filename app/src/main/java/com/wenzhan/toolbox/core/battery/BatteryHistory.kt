package com.wenzhan.toolbox.core.battery

import android.content.Context
import android.content.SharedPreferences
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 电量记录（纯本地，按电池编号分桶）：
 * - 只保存「真实采样点」{时间, 电量%, 是否正在充电}；保留最近 7 天；不保存任何推断数据。
 * - 打点时机：每次成功拿到电池快照（打开 APP / 手动刷新 / 充电前台 60s 刷新 / 小组件刷新 / 常驻通知监控轮询）。
 * - 充电会话按「打开即标记」规则由采样点即时推导（见 [sessions]）：
 *     上次在充电 + 这次仍充电 → 同一段连续充电（中间没打开也算连续）
 *     上次在充电 + 这次不在充电 → 这段在本次打开时刻结束
 *     上次不在充电 + 这次在充电 → 新的一段从这次开始
 */
object BatteryHistory {

    data class Point(val t: Long, val soc: Int, val chg: Boolean)

    /** 充电会话区间（开始/结束都为观察时刻；结束点为下一次打开看到「不在充电」的时刻，或最后看到的充电时刻）。 */
    data class Session(val start: Long, val end: Long)

    const val KEEP_MS = 7L * 24 * 3600 * 1000
    private const val MAX_POINTS = 2600
    private const val MIN_INTERVAL_MS = 4 * 60 * 1000L   // 同值最小采样间隔
    private const val SOC_CHANGE_MIN_MS = 60 * 1000L     // 电量变化最小间隔
    private const val STATE_CHANGE_MIN_MS = 5 * 1000L    // 充电状态变化最小间隔

    private const val PREFS = "wenzhan_history"

    private var sp: SharedPreferences? = null
    private val cache = HashMap<String, MutableList<Point>>()
    private val _tick = MutableStateFlow(0L)

    /** 记录变化信号：每次 record/clear 后更新为当前时间，UI 以它为 key 重新读取。 */
    val tick: StateFlow<Long> = _tick

    /** 可由 Application 启动时调用；未调用时首次读写会从 [AppStore.appContext] 懒初始化。 */
    fun init(ctx: Context) {
        if (sp != null) return
        sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    private fun ensureInit() {
        if (sp == null) AppStore.appContext?.let { init(it) }
    }

    private fun key(sn: String) = "h_${sn.uppercase()}"

    /** 纯函数：是否应该落一个新采样点（便于单测）。 */
    internal fun shouldRecord(last: Point?, soc: Int, charging: Boolean, now: Long): Boolean {
        if (last == null) return true
        return when {
            last.chg != charging -> now - last.t >= STATE_CHANGE_MIN_MS
            last.soc != soc -> now - last.t >= SOC_CHANGE_MIN_MS
            else -> now - last.t >= MIN_INTERVAL_MS
        }
    }

    /** 纯函数：按「打开即标记」规则从有序采样点推导充电会话。 */
    fun sessions(points: List<Point>): List<Session> {
        val out = ArrayList<Session>()
        var start = -1L
        var end = -1L
        for (p in points) {
            if (p.chg) {
                if (start < 0) start = p.t
                end = p.t
            } else if (start >= 0) {
                out.add(Session(start, p.t))
                start = -1L
                end = -1L
            }
        }
        if (start >= 0) out.add(Session(start, end))
        return out
    }

    private fun load(sn: String): MutableList<Point> {
        val k = sn.uppercase()
        cache[k]?.let { return it }
        ensureInit()
        val raw = runCatching { sp?.getString(key(k), "[]") ?: "[]" }.getOrDefault("[]")
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val out = ArrayList<Point>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val t = o.optLong("t", 0L)
            if (t <= 0L) continue
            out.add(Point(t, o.optInt("s", 0).coerceIn(0, 100), o.optBoolean("c", false)))
        }
        out.sortBy { it.t }
        cache[k] = out
        return out
    }

    private fun save(sn: String, pts: List<Point>) {
        ensureInit()
        val arr = JSONArray()
        for (p in pts) arr.put(JSONObject().put("t", p.t).put("s", p.soc).put("c", p.chg))
        sp?.edit()?.putString(key(sn), arr.toString())?.apply()
    }

    /** 成功拿到一次电池快照时调用。 */
    @Synchronized
    fun record(sn: String, soc: Int, charging: Boolean, now: Long = System.currentTimeMillis()) {
        if (sn.isBlank()) return
        val pts = load(sn)
        if (!shouldRecord(pts.lastOrNull(), soc, charging, now)) return
        pts.add(Point(now, soc.coerceIn(0, 100), charging))
        // 7 天滚动淘汰
        val cutoff = now - KEEP_MS
        val firstKeep = pts.indexOfFirst { it.t >= cutoff }.let { if (it < 0) pts.size else it }
        if (firstKeep > 0) pts.subList(0, firstKeep).clear()
        if (pts.size > MAX_POINTS) pts.subList(0, pts.size - MAX_POINTS).clear()
        save(sn, pts)
        _tick.value = now
    }

    /** 某块电池最近 [windowMs] 内的采样点（时间升序）。 */
    @Synchronized
    fun points(sn: String, windowMs: Long = KEEP_MS, now: Long = System.currentTimeMillis()): List<Point> {
        if (sn.isBlank()) return emptyList()
        val from = now - windowMs
        return load(sn).filter { it.t >= from }.toList()
    }

    @Synchronized
    fun clear(sn: String) {
        if (sn.isBlank()) return
        cache.remove(sn.uppercase())
        ensureInit()
        sp?.edit()?.remove(key(sn))?.apply()
        _tick.value = System.currentTimeMillis()
    }

    /** 曲线连续性阈值：常驻监控间隔的 2.5 倍（至少 12 分钟）。超过该间隔视为没记录、不连线。 */
    fun continuityMs(): Long = maxOf(12 * 60 * 1000L, AppStore.intervalSec.coerceIn(15, 3600) * 2500L)
}
