package com.wenzhan.toolbox.core.remote

import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 远程配置仓库：拉取 → 解析 → 本地缓存兜底。
 * 拉取失败静默使用缓存，完全不影响本地功能（设计文档 §3）。
 * 节流：60 秒内不重复拉取（手动 force 跳过）。
 */
object RemoteConfigRepository {

    data class UiState(
        val config: RemoteConfigClient.RemoteConfig? = null,
        val loading: Boolean = false,
        val lastError: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private var lastFetchMs = 0L
    private const val THROTTLE_MS = 60_000L

    /** 拉取远程配置。force=true 跳过节流（手动刷新/重试用）。 */
    fun refreshAsync(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFetchMs < THROTTLE_MS) return
        lastFetchMs = now

        Thread {
            val raw = RemoteConfigClient.fetchRaw()
            val cfg = raw?.let { RemoteConfigClient.parse(it) }
            when {
                cfg != null -> {
                    AppStore.remoteConfigJson = raw
                    // 强更持久化:拉到 forceUpdate 且需升级 → 记住;本地版本追上 → 解除。
                    // 这样断网/清缓存也无法绕过强更(简单可靠的补丁思路)。
                    val u = cfg.update
                    val local = com.wenzhan.toolbox.BuildConfig.VERSION_NAME
                    if (u != null && u.versionName.isNotEmpty()) {
                        if (RemoteConfigClient.shouldUpgrade(u.versionName, local)) {
                            if (u.forceUpdate) {
                                AppStore.forcedUpdateJson = with(RemoteConfigClient) { u.toJsonString() }
                            } else {
                                AppStore.forcedUpdateJson = null // 非强更不持久化
                            }
                        } else {
                            AppStore.forcedUpdateJson = null // 本地已追上,解除
                        }
                    }
                    _state.value = _state.value.copy(config = cfg, loading = false, lastError = null)
                }
                else -> {
                    // 拉取/解析失败：用上次成功缓存兜底
                    val cached = AppStore.remoteConfigJson?.let { RemoteConfigClient.parse(it) }
                    _state.value = _state.value.copy(
                        config = cached, loading = false,
                        lastError = if (cached == null) "拉取失败" else null
                    )
                }
            }
        }.start()
    }

}
