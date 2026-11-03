package com.wenzhan.toolbox.core.battery

import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
    ) {
        companion object {
            fun from(s: BatteryProtocolClient.Snapshot) = Snapshot(
                s.volume, s.voltage, s.current, s.soh, s.cycle, s.temp, s.capacity,
                s.chargePower, s.estimateFull, s.reportTime, s.lng, s.lat, s.cells, s.diffMv, s.typeName
            )
        }
    }

    data class UiState(
        val loading: Boolean = false,
        val snapshot: Snapshot? = null,
        val expired: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    /** 统一落状态:凡终态(成功/失败/失效)同步推送桌面小组件。 */
    private fun set(next: UiState) {
        _state.value = next
        com.wenzhan.toolbox.widget.BatteryWidget.push(AppStore.appContext, next)
    }

    private val client = BatteryProtocolClient { AppStore.token }
    private var lastSnapshot: Snapshot? = null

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
                    lastSnapshot = BatteryRepository.Snapshot.from(snap)
                    set(_state.value.copy(loading = false, snapshot = lastSnapshot))
                } ?: set(_state.value.copy(loading = false, error = "返回解析失败"))
            }
        }.start()
    }
}
