package com.eclipse.thermal

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*

private const val releases = "$projectUrl/releases"
private val stable = Regex("[vV]?[0-9]+(?:\\.[0-9]+){1,3}")

internal fun newerRelease(remote: String, current: String): Boolean {
    fun parts(tag: String): List<Int> {
        require(stable.matches(tag))
        val version = tag.trimStart('v', 'V')
        // 已发布的 1.2.10、1.2.12 位于 1.2.0 与 1.2.2 之间。
        return when (version) {
            "1.2.10" -> listOf(1, 2, 1, 10)
            "1.2.12" -> listOf(1, 2, 1, 12)
            else -> version.split('.').map { it.toInt() }
        }
    }
    val a = parts(remote)
    val b = parts(current)
    for (i in 0..3) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

private fun latestRelease(): String {
    val connection = URL("$releases/latest").openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        check(connection.responseCode in 300..399)
        val location = requireNotNull(connection.getHeaderField("Location"))
        val target = URL(connection.url, location).toExternalForm()
        return target.removePrefix("$releases/tag/").also { require(stable.matches(it)) }
    } finally {
        connection.disconnect()
    }
}

class AppUpdates(private val scope: CoroutineScope) {
    var checking by mutableStateOf(false)
        private set
    var available by mutableStateOf<String?>(null)
        private set
    var feedback by mutableStateOf<String?>(null)
        private set
    private var manual = false
    val label get() = if (checking) "正在检查更新…" else "检查更新"

    fun check(automatic: Boolean = false) {
        if (!automatic) manual = true
        if (checking) return
        checking = true
        scope.launch {
            try {
                val tag = withContext(Dispatchers.IO) { latestRelease() }
                if (newerRelease(tag, BuildConfig.VERSION_NAME)) available = tag
                else if (manual) feedback = "已是最新版本 ${BuildConfig.VERSION_NAME}"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (manual) feedback = "无法获取 GitHub 发布信息，请稍后重试"
            } finally {
                checking = false
                manual = false
            }
        }
    }

    fun dismiss() {
        feedback = null
        available = null
    }
}

@Composable
internal fun ReleaseDialog(updates: AppUpdates) {
    val context = LocalContext.current
    val tag = updates.available
    if (tag != null) {
        AppDialog(
            onDismissRequest = updates::dismiss,
            title = { Text("发现新版本 $tag") },
            text = { Text("当前版本 ${BuildConfig.VERSION_NAME}。前往 GitHub 查看更新说明并下载新版定制温控。") },
            dismissButton = { DialogCancel(updates::dismiss) { Text("稍后再说") } },
            confirmButton = {
                DialogConfirm({
                    updates.dismiss()
                    context.openProject("/releases/tag/$tag")
                }) { Text("前往更新") }
            },
        )
    } else updates.feedback?.let { message ->
        AppDialog(
            onDismissRequest = updates::dismiss,
            text = { Text(message) },
            confirmButton = { DialogConfirm(updates::dismiss) { Text("知道了") } },
        )
    }
}
