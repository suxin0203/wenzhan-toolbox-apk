package com.wenzhan.toolbox.core.battery

import androidx.compose.ui.graphics.asImageBitmap
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.CancellationException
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
        val mosSwitch: Int? = null, // 1=开 0=关(放电限制中) null=未知(保持原值)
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

    /** 每电池控制请求头 customerBatterySign 缓存：按 SN 配对，切电池自动失效（v0.8.0 审查修正） */
    @Volatile
    private var batterySignCache: Pair<String, String>? = null

    /** 请求进行中标志：静默刷新也要防重入（loading 不置位时无法用它判断）。 */
    @Volatile
    private var refreshInFlight = false

    /** silent=true：充电模式 60s 自动刷新用，不置 loading（无下拉指示、不闪"正在获取"），成功时顺带清旧错误。 */
    fun refresh(silent: Boolean = false) {
        if (refreshInFlight) return
        refreshInFlight = true
        if (!silent) _state.value = _state.value.copy(loading = true, error = null, expired = false)
        Thread {
            try {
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
                        client.parseCustomerBatterySign(resp.body)?.let { batterySignCache = sn to it }
                        lastSnapshot = BatteryRepository.Snapshot.from(snap)
                        // 电量记录：每次成功拿到快照都尝试打点（内部按间隔/状态变化节流，异常不影响刷新）
                        runCatching {
                            val a = BatteryFormat.currentANum(snap.current)
                            BatteryHistory.record(sn, snap.volume, !a.isNaN() && a > 0)
                        }
                        set(_state.value.copy(loading = false, snapshot = lastSnapshot, error = null))
                    } ?: set(_state.value.copy(loading = false, error = "返回解析失败"))
                }
            } finally {
                refreshInFlight = false
            }
        }.start()
    }

    // ================= v0.8.0 电池控制四件套（云端通道，小程序同款） =================

    private fun needSn(): String =
        AppStore.batterySn.ifBlank { throw IllegalStateException("未设置电池编号") }

    /** token 失效统一处理：清 token（小程序同款语义），提示重新登录 */
    private fun tokenExpiredResult(): CtrlResult {
        AppStore.token = ""
        return CtrlResult(false, "登录已失效，请重新登录")
    }

    /** 控制类统一异常出口（inline 使块内可 return@withContext 非局部返回）：取消必须重抛 */
    private inline fun guard(block: () -> CtrlResult): CtrlResult =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            CtrlResult(false, t.message ?: "操作异常")
        }

    /** 兜底解析 customerBatterySign：从 getBatteryList 里找当前 SN 对应项（防御两种 data 形状） */
    private fun resolveSign(sn: String): String? {
        batterySignCache?.let { (cachedSn, sign) -> if (cachedSn == sn) return sign }
        val resp = client.getBatteryList()
        if (!resp.success || resp.expired) return batterySignCache?.takeIf { it.first == sn }?.second
        runCatching {
            val root = org.json.JSONObject(resp.body).optJSONObject("data")
            // 形状一：data.batteryList[]；形状二：data 本身是数组（防御）
            val arr = root?.optJSONArray("batteryList") ?: org.json.JSONObject(resp.body).optJSONArray("data")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optString("batterySn") == sn || item.optString("batteryId") == sn) {
                        item.optString("customerBatterySign").takeIf { it.isNotEmpty() }
                            ?.let { batterySignCache = sn to it }
                        break
                    }
                }
            }
        }
        return batterySignCache?.takeIf { it.first == sn }?.second
    }

    /** MOS 放电开关：addTask → 轮询任务详情（5s 间隔，最长 60s），status 5=成功 3/4=失败 */
    suspend fun mosSet(open: Boolean): CtrlResult = withContext(Dispatchers.IO) {
        guard {
            val sn = needSn()
            val sign = resolveSign(sn)
            val add = client.mosAddTask(sn, open, sign)
            if (add.expired) return@withContext tokenExpiredResult()
            if (!add.success) return@withContext CtrlResult(false, add.message ?: "创建任务失败")
            val taskId = runCatching {
                org.json.JSONObject(add.body).optJSONObject("data")?.optLong("id", -1L) ?: -1L
            }.getOrDefault(-1L)
            if (taskId <= 0) return@withContext CtrlResult(true, "任务已提交（无任务号，结果以电池实际状态为准）")
            repeat(12) {
                kotlinx.coroutines.delay(5000)
                val d = client.mosTaskDetail(taskId, sign)
                if (d.expired) return@withContext tokenExpiredResult()
                val data = runCatching { org.json.JSONObject(d.body).optJSONObject("data") }.getOrNull()
                val status = data?.optInt("status", 0) ?: 0
                when (status) {
                    5 -> return@withContext CtrlResult(true, if (open) "MOS放电已开启，连接车辆后状态更新" else "MOS放电已关闭")
                    3, 4 -> return@withContext CtrlResult(false, data?.optString("failMsg")?.takeIf { it.isNotBlank() } ?: "任务执行失败")
                }
            }
            CtrlResult(false, "任务超时：结果未知，请以电池实际状态为准")
        }
    }

    /** 读当前充电限流（安培；未设置返回 null） */
    suspend fun chargeCurrent(): Pair<Int?, String> = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val resp = client.getChargeCurrent(sn, resolveSign(sn))
            if (resp.expired) {
                AppStore.token = ""
                return@withContext null to "登录已失效，请重新登录"
            }
            if (!resp.success) return@withContext null to (resp.message ?: "读取失败")
            val v = runCatching {
                org.json.JSONObject(resp.body).optJSONObject("data")?.optInt("chargeCurrent", -1) ?: -1
            }.getOrDefault(-1)
            (v.takeIf { it > 0 }) to ""
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            null to (t.message ?: "读取异常")
        }
    }

    /** 充电限流设置（1~max 整数，与小程序同款校验） */
    suspend fun chargeCurrentSet(current: Int, max: Int): CtrlResult = withContext(Dispatchers.IO) {
        if (current < 1 || current > max) return@withContext CtrlResult(false, "请输入1-${max}之间的数字")
        guard {
            val sn = needSn()
            val resp = client.setChargeCurrent(sn, current, resolveSign(sn))
            if (resp.expired) return@withContext tokenExpiredResult()
            if (resp.success) CtrlResult(true, "修改成功，设置电流中")
            else CtrlResult(false, resp.message ?: "设置失败")
        }
    }

    /** 鸣笛寻电池（调用侧自行节流） */
    suspend fun whistle(): CtrlResult = withContext(Dispatchers.IO) {
        guard {
            val sn = needSn()
            val resp = client.whistle(sn, resolveSign(sn))
            if (resp.expired) return@withContext tokenExpiredResult()
            if (resp.success) CtrlResult(true, "已发送，听声寻电池")
            else CtrlResult(false, resp.message ?: "鸣笛失败")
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
        val ok: Boolean = false, // false=规格拉取失败，全部为缺省值（UI 提示"按默认档位处理"）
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
            if (resp.expired) {
                AppStore.token = ""
                return@withContext fallback
            }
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
                val gearRaw = runCatching {
                    val g = d.optJSONArray("gearLevels")
                    if (g != null && g.length() > 0) (0 until g.length()).map { g.optInt(it) } else null
                }.getOrNull()
                val maxRaw = d.optInt("maxChargeCurrent", 20).takeIf { it > 0 } ?: 20
                entries += SpecEntry(
                    model = d.optString("batteryModel"),
                    spec = d.optString("batterySpec"),
                    baseUrl = d.optString("baseUrl").takeIf { it.isNotEmpty() } ?: d.optString("url"),
                    darkUrl = d.optString("darkUrl"),
                    // v0.8.0 审查 P2-11:过滤非法档位并去重排序
                    gearLevels = (gearRaw ?: listOf(5, 10, 15, 20)).filter { it in 1..maxRaw }.distinct().sorted(),
                    maxCurrent = maxRaw,
                    showMos = d.optBoolean("showMosSwitch", true),
                )
                if (gears == null) gears = entries.first().gearLevels
                if (max == null) max = entries.first().maxCurrent
                if (showMos == null) showMos = entries.first().showMos
            }
            BatterySpecs(
                ok = true, entries = entries,
                gearLevels = gears ?: fallback.gearLevels,
                maxCurrent = max ?: fallback.maxCurrent,
                showMos = showMos ?: true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            fallback
        }
    }

    /** 下载出厂规格整图（v0.8.0 审查 P0-2:总像素上限降采样防竖长图 OOM + 连接超时），失败返回 null */
    suspend fun fetchSpecImage(url: String): androidx.compose.ui.graphics.ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.inputStream.use { input ->
                val bytes = input.readBytes()
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                val maxPixels = 10_000_000L // 约 10MP 上限（长图整页可读，内存 ≤40MB）
                while (bounds.outWidth.toLong() * bounds.outHeight / (sample.toLong() * sample) > maxPixels) {
                    sample *= 2
                }
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?.asImageBitmap()
            }
        }.getOrNull()
    }

    /** 进行中的 MOS 任务类型：3=关闭中 4=开启中 null=无 */
    suspend fun mosOngoingTaskType(): Int? = withContext(Dispatchers.IO) {
        try {
            val sn = needSn()
            val resp = client.mosOngoingTask(sn, resolveSign(sn))
            if (resp.expired) return@withContext null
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
        guard {
            val sn = needSn()
            val resp = client.mosOngoingTask(sn, resolveSign(sn))
            if (resp.expired) return@withContext tokenExpiredResult()
            val id = runCatching {
                org.json.JSONObject(resp.body).optJSONObject("data")?.optLong("id", -1L) ?: -1L
            }.getOrDefault(-1L)
            if (id <= 0) return@withContext CtrlResult(false, "无进行中任务")
            val sign = resolveSign(sn)
            repeat(12) {
                kotlinx.coroutines.delay(5000)
                val d = client.mosTaskDetail(id, sign)
                if (d.expired) return@withContext tokenExpiredResult()
                val data = runCatching { org.json.JSONObject(d.body).optJSONObject("data") }.getOrNull()
                when (data?.optInt("status", 0) ?: 0) {
                    5 -> return@withContext CtrlResult(true, if (targetOpen) "MOS放电已开启" else "MOS放电已关闭")
                    3, 4 -> return@withContext CtrlResult(false, data?.optString("failMsg")?.takeIf { it.isNotBlank() } ?: "任务执行失败")
                }
            }
            CtrlResult(false, "任务超时：结果未知，请以电池实际状态为准")
        }
    }
}
