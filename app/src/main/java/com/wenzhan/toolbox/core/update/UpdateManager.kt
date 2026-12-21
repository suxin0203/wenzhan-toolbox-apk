package com.wenzhan.toolbox.core.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.graphics.asImageBitmap
import com.wenzhan.toolbox.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v0.8.x 应用内自动更新（GitHub Releases 同源，零第三方依赖）：
 * 检查 = releases/latest API（tag 版本号分段比较）；下载 = 系统 DownloadManager
 * （断点续传 + 通知栏进度系统自带）；安装 = FileProvider + 系统安装器
 * （REQUEST_INSTALL_PACKAGES + 未知应用授权引导）。
 * 国内网络：检查失败可重试；下载失败/过慢可一键镜像加速（第三方 ghproxy 中转，重试直连亦可）。
 */
object UpdateManager {

    sealed class State {
        data object Idle : State()
        data object Checking : State()
        data object UpToDate : State()
        data class Error(val message: String) : State()
        data class Available(
            val versionName: String,
            val body: String,
            val assetUrl: String,
            val sizeText: String,
            val forceUpdate: Boolean, // 第二位数(minor)更大 → 必须更新；仅 patch 更新不强制
        ) : State()

        data class Downloading(
            val percent: Int,
            val progressText: String,
            val speedText: String,
            val slow: Boolean,
            val viaMirror: Boolean,
        ) : State()

        data class DownloadFailed(
            val viaMirror: Boolean, // 失败时用的是哪个通道（重试按钮换另一条）
            val message: String,
        ) : State()

        data object InstallReady : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private const val API_LATEST =
        "https://api.github.com/repos/suxin0203/wenzhan-toolbox-apk/releases/latest"
    private const val MIRROR_PREFIX = "https://mirror.ghproxy.com/"
    private const val LOCAL_SUBDIR = "update"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var downloadJob: Job? = null
    private var enqueueId = -1L
    private var pendingInstall = false
    private var assetFileName = ""

    private fun dm(context: Context): DownloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    // ---------- 检查 ----------

    fun check() {
        if (_state.value is State.Checking || _state.value is State.Downloading) return
        _state.value = State.Checking
        scope.launch {
            val rel = runCatching { fetchLatest() }.getOrNull()
            when {
                rel == null || rel.assetUrl.isEmpty() ->
                    _state.value = State.Error("更新检查失败，建议重新检查（网络原因）")
                isNewer(rel.tag, BuildConfig.VERSION_NAME) ->
                    _state.value = State.Available(
                        versionName = rel.tag.removePrefix("v").removePrefix("V"),
                        body = rel.body,
                        assetUrl = rel.assetUrl,
                        sizeText = fmtSize(rel.size),
                        forceUpdate = isForceUpdate(rel.tag, BuildConfig.VERSION_NAME),
                    )
                else -> _state.value = State.UpToDate
            }
        }
    }

    private class LatestRelease(
        val tag: String,
        val body: String,
        val assetUrl: String,
        val size: Long,
    )

    private fun fetchLatest(): LatestRelease {
        val conn = java.net.URL(API_LATEST).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "wenzhan-toolbox-app")
        conn.inputStream.use { ins ->
            val obj = org.json.JSONObject(ins.bufferedReader().readText())
            var url = ""
            var size = 0L
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        url = a.optString("browser_download_url")
                        size = a.optLong("size", 0L)
                        break
                    }
                }
            }
            return LatestRelease(obj.optString("tag_name"), obj.optString("body"), url, size)
        }
    }

    /** 强制更新规则（用户定稿）：第二位数（minor）比本地大 → 必须；仅第三位（patch）更新不强制 */
    fun isForceUpdate(remoteTag: String, localVersion: String): Boolean {
        fun seg(v: String) = v.removePrefix("v").removePrefix("V")
            .split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = seg(remoteTag)
        val b = seg(localVersion)
        val aMajor = a.getOrElse(0) { 0 }; val aMinor = a.getOrElse(1) { 0 }
        val bMajor = b.getOrElse(0) { 0 }; val bMinor = b.getOrElse(1) { 0 }
        return aMajor > bMajor || (aMajor == bMajor && aMinor > bMinor)
    }

    /** tag 版本号分段比较：v0.9.0 > 0.8.0（主流方案） */
    private fun isNewer(remoteTag: String, localVersion: String): Boolean {
        fun seg(v: String) = v.removePrefix("v").removePrefix("V")
            .split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = seg(remoteTag)
        val b = seg(localVersion)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    // ---------- 下载（系统 DownloadManager：断点续传 + 通知栏进度） ----------

    fun download(context: Context, viaMirror: Boolean = false) {
        val s = _state.value
        val rel = (s as? State.Available) ?: return
        downloadJob?.cancel()
        assetFileName = rel.assetUrl.substringAfterLast('/')
        val url = if (viaMirror) MIRROR_PREFIX + rel.assetUrl else rel.assetUrl
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle("文栈工具箱 ${rel.versionName}")
            setDescription("更新包下载中…")
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setDestinationInExternalFilesDir(context, null, "$LOCAL_SUBDIR/$assetFileName")
        }
        enqueueId = dm(context).enqueue(request)
        _state.value = State.Downloading(0, "0 MB / ${rel.sizeText}", "", slow = false, viaMirror = viaMirror)
        downloadJob = scope.launch { poll(context, 0L, viaMirror) } // 总大小以 DownloadManager 查询为准
    }

    /** 失败后的重试：直连失败自动换镜像，镜像失败换回直连 */
    fun retryDownload(context: Context) {
        val s = _state.value
        if (s !is State.DownloadFailed) return
        download(context, viaMirror = !s.viaMirror)
    }

    private suspend fun poll(context: Context, totalKnown: Long, viaMirror: Boolean) {
        val query = DownloadManager.Query().setFilterById(enqueueId)
        val startedAt = System.currentTimeMillis()
        var lastBytes = 0L
        var lastAt = startedAt
        var speedText = ""
        var slow = false
        while (true) {
            delay(1000)
            val cursor = dm(context).query(query) ?: continue
            cursor.use { c ->
                if (!c.moveToFirst()) return
                val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    _state.value = State.InstallReady
                    return
                }
                if (status == DownloadManager.STATUS_FAILED) {
                    _state.value = State.DownloadFailed(viaMirror, "下载失败")
                    return
                }
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    .takeIf { it > 0 } ?: totalKnown
                val now = System.currentTimeMillis()
                val elapsed = now - lastAt
                if (elapsed >= 1000) {
                    val bps = (done - lastBytes) * 1000 / elapsed
                    speedText = if (bps > 0) fmtSize(bps) + "/s" else ""
                    lastBytes = done
                    lastAt = now
                }
                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                // 慢速判定：超过 10 秒进度不足 3% → 提示切网络/镜像
                if (now - startedAt > 10_000 && pct < 3 && !slow) slow = true
                _state.value = State.Downloading(
                    percent = pct,
                    progressText = "${fmtSize(done)} / ${fmtSize(total)}",
                    speedText = speedText,
                    slow = slow,
                    viaMirror = viaMirror,
                )
            }
        }
    }

    // ---------- 安装（未知应用权限引导 + FileProvider 拉起系统安装器） ----------

    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun install(context: Context) {
        if (_state.value !is State.InstallReady) return
        if (!canInstall(context)) {
            // 首次安装更新：跳系统「允许安装未知应用」授权页，回来后由 onHostResumed 自动续装
            pendingInstall = true
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.packageName),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return
        }
        fireInstall(context)
    }

    /** 宿主页面 onResume 调用：授权回来后自动继续安装 */
    fun onHostResumed(context: Context) {
        if (pendingInstall && canInstall(context)) {
            pendingInstall = false
            fireInstall(context)
        }
    }

    private fun fireInstall(context: Context) {
        val file = File(context.getExternalFilesDir(null), "$LOCAL_SUBDIR/$assetFileName")
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(intent) }
    }

    // ---------- 工具 ----------

    private fun fmtSize(bytes: Long): String = when {
        bytes >= 1_048_576 -> String.format(java.util.Locale.CHINA, "%.1fMB", bytes / 1_048_576.0)
        bytes >= 1024 -> String.format(java.util.Locale.CHINA, "%.0fKB", bytes / 1024.0)
        else -> "${bytes}B"
    }
}
