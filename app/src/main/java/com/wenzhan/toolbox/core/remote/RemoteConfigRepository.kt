package com.wenzhan.toolbox.core.remote

import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 远程配置仓库：拉取 → 解析 → 本地缓存兜底。
 * 拉取失败静默使用缓存，完全不影响本地功能（设计文档 §3）。
 */
object RemoteConfigRepository {

    data class UiState(
        val config: RemoteConfigClient.RemoteConfig? = null,
        val loading: Boolean = false,
        val lastError: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    /** 用户点「稍后」的版本：本版本不再弹升级提示（换更新版本号会重新提示）。 */
    fun ackUpgrade(versionCode: Int) {
        AppStore.ignoredUpgradeCode = versionCode
    }

    fun refreshAsync() {
        Thread {
            val raw = RemoteConfigClient.fetchRaw()
            val cfg = raw?.let { RemoteConfigClient.parse(it) }
            when {
                cfg != null -> {
                    AppStore.remoteConfigJson = raw
                    _state.value = UiState(config = cfg)
                }
                else -> {
                    // 拉取/解析失败：用上次成功缓存兜底
                    val cached = AppStore.remoteConfigJson?.let { RemoteConfigClient.parse(it) }
                    _state.value = UiState(config = cached, lastError = if (cached == null) "拉取失败" else null)
                }
            }
        }.start()
    }
}
