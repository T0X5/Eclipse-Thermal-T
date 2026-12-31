package com.t0x5.thermal

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*

private const val releases = "$projectUrl/releases"
private const val mainVersionUrl =
    "https://raw.githubusercontent.com/T0X5/Eclipse-Thermal-T/main/core/Cargo.toml"
internal const val upstreamProjectUrl = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android"
private const val upstreamReleases = "$upstreamProjectUrl/releases"
private const val upstreamVersionUrl =
    "https://raw.githubusercontent.com/Asphyxia-QAQ/Eclipse-Thermal-Android/main/core/Cargo.toml"

internal fun newerRelease(remote: String, current: String): Boolean =
    UpdateVersion.newer(remote, current)

private data class RemoteVersion(val version: String, val release: Boolean)

private fun fetchReleaseTag(base: String): String? {
    val connection = URL("$base/releases/latest").openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.connectTimeout = 6000
        connection.readTimeout = 6000
        if (connection.responseCode !in 300..399) return null
        val location = requireNotNull(connection.getHeaderField("Location"))
        val target = URL(connection.url, location).toExternalForm()
        return UpdateVersion.releaseTag(base, target)
    } finally {
        connection.disconnect()
    }
}

private fun fetchMainVersion(url: String): String? {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = true
        connection.useCaches = false
        connection.connectTimeout = 6000
        connection.readTimeout = 6000
        if (connection.responseCode != 200) return null
        val text = connection.inputStream.bufferedReader().use { it.readText() }
        return UpdateVersion.cargo(text)
    } finally {
        connection.disconnect()
    }
}

/** Release tag first; when the repo has no published release, fall back to main's Cargo.toml. */
private fun latestVersion(releaseBase: String, mainUrl: String): RemoteVersion? {
    fetchReleaseTag(releaseBase)?.let { return RemoteVersion(it, true) }
    fetchMainVersion(mainUrl)?.let { return RemoteVersion(it, false) }
    return null
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT).show() }
}

class AppUpdates(private val scope: CoroutineScope) {
    var checking by mutableStateOf(false)
        private set
    var available by mutableStateOf<String?>(null)
        private set
    var availableRelease by mutableStateOf(true)
        private set
    var feedback by mutableStateOf<String?>(null)
        private set
    val label get() = if (checking) "正在检查更新…" else "检查更新"

    var upstreamChecking by mutableStateOf(false)
        private set
    var upstreamAvailable by mutableStateOf<String?>(null)
        private set
    var upstreamFeedback by mutableStateOf<String?>(null)
        private set
    val upstreamLabel get() = if (upstreamChecking) "正在检查上游更新…" else "检查上游更新"

    fun check() {
        if (checking) return
        checking = true
        scope.launch {
            try {
                val remote =
                    withContext(Dispatchers.IO) { latestVersion(releases, mainVersionUrl) }
                        ?: error("no version found")
                val shown = UpdateVersion.display(remote.version)
                if (newerRelease(remote.version, BuildConfig.VERSION_NAME)) {
                    available = shown
                    availableRelease = remote.release
                } else feedback = "已是最新版本 ${BuildConfig.VERSION_NAME}"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback = "无法获取 GitHub 发布信息，请稍后重试"
            } finally {
                checking = false
            }
        }
    }

    fun checkUpstream() {
        if (upstreamChecking) return
        upstreamChecking = true
        scope.launch {
            try {
                val remote =
                    withContext(Dispatchers.IO) {
                        latestVersion(upstreamReleases, upstreamVersionUrl)
                    } ?: error("no upstream version found")
                val shown = UpdateVersion.display(remote.version)
                val cmp = UpdateVersion.compareBase(remote.version, BuildConfig.VERSION_NAME)
                when {
                    cmp > 0 -> upstreamAvailable = shown
                    cmp == 0 ->
                        upstreamFeedback =
                            "上游最新版本 $shown，当前版本 ${BuildConfig.VERSION_NAME} 已同步上游"
                    else ->
                        upstreamFeedback =
                            "上游最新版本 $shown，当前版本 ${BuildConfig.VERSION_NAME} 已领先上游"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                upstreamFeedback = "无法获取上游发布信息，请稍后重试"
            } finally {
                upstreamChecking = false
            }
        }
    }

    fun dismiss() {
        feedback = null
        available = null
        upstreamFeedback = null
        upstreamAvailable = null
    }
}

@Composable
internal fun ReleaseDialog(updates: AppUpdates) {
    val context = LocalContext.current
    val tag = updates.available
    val upstreamTag = updates.upstreamAvailable
    val message = updates.feedback ?: updates.upstreamFeedback
    when {
        tag != null -> {
            val release = updates.availableRelease
            AppDialog(
                onDismissRequest = updates::dismiss,
                title = { Text(if (release) "发现新版本 $tag" else "发现新开发版本 $tag") },
                text = {
                    Text(
                        if (release)
                            "当前版本 ${BuildConfig.VERSION_NAME}。前往 GitHub 查看更新说明并下载新版定制温控T。"
                        else
                            "当前版本 ${BuildConfig.VERSION_NAME}。仓库主分支已有更新版本，前往 GitHub 查看最新提交。"
                    )
                },
                dismissButton = { DialogCancel(updates::dismiss) { Text("稍后再说") } },
                confirmButton = {
                    DialogConfirm({
                        updates.dismiss()
                        openUrl(
                            context,
                            if (release) "$releases/tag/$tag" else "$projectUrl/commits/main",
                        )
                    }) { Text("前往更新") }
                },
            )
        }
        upstreamTag != null ->
            AppDialog(
                onDismissRequest = updates::dismiss,
                title = { Text("发现上游新版本 $upstreamTag") },
                text = {
                    Text(
                        "当前版本 ${BuildConfig.VERSION_NAME}（基于上游 ${UpdateVersion.base(BuildConfig.VERSION_NAME)}）。" +
                            "上游仓库 Asphyxia-QAQ/Eclipse-Thermal-Android 已发布 $upstreamTag，可前往查看更新内容。"
                    )
                },
                dismissButton = { DialogCancel(updates::dismiss) { Text("稍后再说") } },
                confirmButton = {
                    DialogConfirm({
                        updates.dismiss()
                        openUrl(context, upstreamProjectUrl)
                    }) { Text("前往查看") }
                },
            )
        message != null ->
            AppDialog(
                onDismissRequest = updates::dismiss,
                text = { Text(message) },
                confirmButton = { DialogConfirm(updates::dismiss) { Text("知道了") } },
            )
    }
}
