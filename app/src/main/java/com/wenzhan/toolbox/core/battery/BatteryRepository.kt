package com.wenzhan.toolbox.core.battery

import androidx.compose.ui.graphics.asImageBitmap
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * 电池状态仓库（扁平状态，供首页/详情/通知/悬浮窗共用）。
 * 刷新期间保留上一次快照（loading=true），UI 不再闪 0%。
 */
object BatteryRepository {

    data class Snapshot(
        val volume: Int,
        val voltage: String,
        val current: String,
        val soh: String,
        val cycle: String,
        val temp: String,
        val capacity: String,
        val chargePower: String,
        val estimateFull: String,
        val reportTime: Long,
        val lng: Double?,
        val lat: Double?,
        val cells: List<Int>,
        val diffMv: Int,
        val typeName: String,
        val mosSwitch: Int? = null,
    ) {
        companion object {
            fun from(s: BatteryProtocolClient.Snapshot) = Snapshot(
                s.volume, s.voltage, s.current, s.soh, s.cycle, s.temp, s.capacity,
                s.chargePower, s.estimateFull, s.reportTime, s.lng, s.lat, s.cells, s.diffMv, s.typeName,
                s.mosSwitch
            )
        }
    }

    data class UiState(
        val loading: Boolean = false,
        val snapshot: Snapshot? = null,
        val expired: Boolean = false,
        val error: String? = null,
    )

    /** 控制类操作统一结果 */
    data class CtrlResult(val ok: Boolean, val message: String)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    /** 统一落状态:凡终态(成功/失败/失效)同步推送桌面小组件。 */
    private fun set(next: UiState) {
        _state.value = next
        com.wenzhan.toolbox.widget.BatteryWidget.push(AppStore.appContext, next)
    }

    private val client = BatteryProtocolClient { AppStore.token }
    private var lastSnapshot: Snapshot? = null

    /** 每电池控制请求头 customerBatterySign（detail 响应 opportunistic 捕获，getBatteryList 兜底） */
    @Volatile
    private var batterySign: String? = null

    fun refresh() {
        if (_state.value.loading) return
        _state.value = _state.value.copy(loading = true, error = null, expired = false)
        Thread {
            val sn = AppStore.batterySn
            val token = AppStore.token
            if (sn.isEmpty() || token.isEmpty()) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = if (token.isEmpty()) "未登录" else "未设置电池 SN"
                )
                return@Thread
            }
            val resp = client.batteryDetail(sn)
            when {
                resp.expired -> {
                    // 失效即清 token（小程序同款语义），设置页登录状态随之显示未登录
                    AppStore.token = ""
                    set(_state.value.copy(loading = false, expired = true))
                }
                !resp.success -> set(
                    _state.value.copy(loading = false, error = resp.message ?: "code=${resp.code ?: "未知"}")
                )
                else -> client.parseSnapshot(resp.body)?.let { snap ->
                    batterySign = client.parseCustomerBatterySign(resp.body) ?: batterySign
                    lastSnapshot = BatteryRepository.Snapshot.from(snap)
                    set(_state.value.copy(loading = false, snapshot = lastSnapshot))
                } ?: set(_state.value.copy(loading = false, error = "返回解析失败"))
            }
        }.start()
    }

    // ================= v0.8.0 电池控制四件套（云端通道，小程序同款） =================

    private fun needSn(): String =
        AppStore.batterySn.ifBlank { throw IllegalStateException("未设置电池编号") }

    /** 兜底解析 customerBatterySign：从 getBatteryList 里找当前 SN 对应项 */
    private fun resolveSign(sn: String): String? {
        batterySign?.let { return it }
        val resp = client.getBatteryList()
        if (resp.success) {
            runCatching {
                val arr = org.json.JSONObject(resp.body).optJSONObject("data")?.optJSONArray("batteryList")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        if (item.optString("batterySn") == sn) {
                            batterySign = item.optString("customerBatterySign").takeIf { it.isNotEmpty() }
                            break
                        }
                    }
                }
            }
        }
        return batterySign
    }

    /** MOS 放电开关：addTask → 轮询任务详情（5s 间隔，最长 60s），status 5=成功 3/4=失败 */
    suspend fun mosSet(open: Boolean): CtrlResult = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val sign = resolveSign(sn)
            val add = client.mosAddTask(sn, open, sign)
            if (!add.success) return@withContext CtrlResult(false, add.message ?: "创建任务失败")
            val taskId = runCatching {
                org.json.JSONObject(add.body).optJSONObject("data")?.optLong("id", -1L) ?: -1L
            }.getOrDefault(-1L)
            if (taskId <= 0) return@withContext CtrlResult(true, "任务已提交（无任务号，结果以电池实际状态为准）")
            repeat(12) {
                kotlinx.coroutines.delay(5000)
                val d = client.mosTaskDetail(taskId, sign)
                val data = runCatching { org.json.JSONObject(d.body).optJSONObject("data") }.getOrNull()
                val status = data?.optInt("status", 0) ?: 0
                when (status) {
                    5 -> return@withContext CtrlResult(true, if (open) "MOS放电已开启，连接车辆后状态更新" else "MOS放电已关闭")
                    3, 4 -> return@withContext CtrlResult(false, data?.optString("failMsg")?.takeIf { it.isNotBlank() } ?: "任务执行失败")
                }
            }
            CtrlResult(false, "任务超时：结果未知，请以电池实际状态为准")
        } catch (t: Throwable) {
            CtrlResult(false, t.message ?: "操作异常")
        }
    }

    /** 读当前充电限流（安培；未设置返回 null） */
    suspend fun chargeCurrent(): Pair<Int?, String> = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val resp = client.getChargeCurrent(sn, resolveSign(sn))
            if (!resp.success) return@withContext null to (resp.message ?: "读取失败")
            val v = runCatching {
                org.json.JSONObject(resp.body).optJSONObject("data")?.optInt("chargeCurrent", -1) ?: -1
            }.getOrDefault(-1)
            (v.takeIf { it > 0 }) to ""
        } catch (t: Throwable) {
            null to (t.message ?: "读取异常")
        }
    }

    /** 充电限流设置（1~max 整数，与小程序同款校验） */
    suspend fun chargeCurrentSet(current: Int, max: Int): CtrlResult = withContext(Dispatchers.IO) {
        if (current < 1 || current > max) return@withContext CtrlResult(false, "请输入1-${max}之间的数字")
        try {
            val sn = needSn()
            val resp = client.setChargeCurrent(sn, current, resolveSign(sn))
            if (resp.success) CtrlResult(true, "修改成功，设置电流中")
            else CtrlResult(false, resp.message ?: "设置失败")
        } catch (t: Throwable) {
            CtrlResult(false, t.message ?: "设置异常")
        }
    }

    /** 鸣笛寻电池（调用侧自行节流） */
    suspend fun whistle(): CtrlResult = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val resp = client.whistle(sn, resolveSign(sn))
            if (resp.success) CtrlResult(true, "已发送，听声寻电池")
            else CtrlResult(false, resp.message ?: "鸣笛失败")
        } catch (t: Throwable) {
            CtrlResult(false, t.message ?: "鸣笛异常")
        }
    }

    /** 电池规格条目（getBatterySpec 的 data[]，含出厂规格整图与限流/MOS 参数） */
    data class SpecEntry(
        val model: String,
        val spec: String,
        val baseUrl: String,
        val darkUrl: String,
        val gearLevels: List<Int>,
        val maxCurrent: Int,
        val showMos: Boolean,
    )

    data class BatterySpecs(
        val entries: List<SpecEntry> = emptyList(),
        val gearLevels: List<Int> = listOf(5, 10, 15, 20),
        val maxCurrent: Int = 20,
        val showMos: Boolean = true,
    )

    /** 电池规格：出厂规格整图（亮/暗）+ 限流档位/上限 + MOS 可见性（data 为数组，首条作参数来源） */
    suspend fun batterySpecs(): BatterySpecs = withContext(Dispatchers.IO) {
        val fallback = BatterySpecs()
        try {
            val sn = needSn()
            val resp = client.getBatterySpec(sn)
            if (!resp.success) return@withContext fallback
            val arr = runCatching {
                org.json.JSONObject(resp.body).optJSONArray("data")
            }.getOrNull() ?: return@withContext fallback
            val entries = mutableListOf<SpecEntry>()
            var gears: List<Int>? = null
            var max: Int? = null
            var showMos: Boolean? = null
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                entries += SpecEntry(
                    model = d.optString("batteryModel"),
                    spec = d.optString("batterySpec"),
                    baseUrl = d.optString("baseUrl").takeIf { it.isNotEmpty() } ?: d.optString("url"),
                    darkUrl = d.optString("darkUrl"),
                    gearLevels = runCatching {
                        val g = d.optJSONArray("gearLevels")
                        if (g != null && g.length() > 0) (0 until g.length()).map { g.optInt(it) } else listOf(5, 10, 15, 20)
                    }.getOrDefault(listOf(5, 10, 15, 20)),
                    maxCurrent = d.optInt("maxChargeCurrent", 20).takeIf { it > 0 } ?: 20,
                    showMos = d.optBoolean("showMosSwitch", true),
                )
                if (gears == null) gears = entries.first().gearLevels
                if (max == null) max = entries.first().maxCurrent
                if (showMos == null) showMos = entries.first().showMos
            }
            BatterySpecs(entries, gears ?: fallback.gearLevels, max ?: fallback.maxCurrent, showMos ?: true)
        } catch (_: Throwable) {
            fallback
        }
    }

    /** 下载出厂规格整图（长图降采样防 OOM），失败返回 null */
    suspend fun fetchSpecImage(url: String): androidx.compose.ui.graphics.ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = java.net.URL(url).readBytes()
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1080) sample *= 2
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?.asImageBitmap()
        }.getOrNull()
    }

    /** 进行中的 MOS 任务类型：3=关闭中 4=开启中 null=无 */
    suspend fun mosOngoingTaskType(): Int? = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val resp = client.mosOngoingTask(sn, resolveSign(sn))
            if (!resp.success) return@withContext null
            runCatching {
                val d = org.json.JSONObject(resp.body).optJSONObject("data")
                d?.optInt("taskType", 0)?.takeIf { it == 3 || it == 4 }
            }.getOrNull()
        } catch (_: Throwable) {
            null
        }
    }

    /** 轮询已有 MOS 任务直到完成（恢复处理中状态用；targetOpen 来自 taskType） */
    suspend fun mosWaitOngoing(targetOpen: Boolean): CtrlResult = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val resp = client.mosOngoingTask(sn, resolveSign(sn))
            val id = runCatching {
                org.json.JSONObject(resp.body).optJSONObject("data")?.optLong("id", -1L) ?: -1L
            }.getOrDefault(-1L)
            if (id <= 0) return@withContext CtrlResult(false, "无进行中任务")
            val sign = resolveSign(sn)
            repeat(12) {
                kotlinx.coroutines.delay(5000)
                val d = client.mosTaskDetail(id, sign)
                val data = runCatching { org.json.JSONObject(d.body).optJSONObject("data") }.getOrNull()
                when (data?.optInt("status", 0) ?: 0) {
                    5 -> return@withContext CtrlResult(true, if (targetOpen) "MOS放电已开启" else "MOS放电已关闭")
                    3, 4 -> return@withContext CtrlResult(false, data?.optString("failMsg")?.takeIf { it.isNotBlank() } ?: "任务执行失败")
                }
            }
            CtrlResult(false, "任务超时：结果未知，请以电池实际状态为准")
        } catch (t: Throwable) {
            CtrlResult(false, t.message ?: "异常")
        }
    }
}
