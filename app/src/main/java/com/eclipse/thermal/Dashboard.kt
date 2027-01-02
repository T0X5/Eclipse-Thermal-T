package com.eclipse.thermal

import android.app.Application
import android.os.Build
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONObject

// 仅在生成规则变化时递增，独立于 APK 版本。
private const val TEMPLATE_REVISION = 1

internal class BrightnessConfig(data: JSONObject?) {
    val enabled = data?.optBoolean("enabled") == true
    val hasOriginal = data?.optBoolean("hasOriginal") == true
    val count = data?.optInt("count") ?: 0
    val error = data?.optString("error")?.takeIf { it.isNotBlank() }
        ?: if (count <= 0) "未读取到温控亮度配置" else null
}

class Dashboard(app: Application) : AndroidViewModel(app) {
    val api = Api(app)
    var marketName by mutableStateOf("${Build.BRAND} · ${Build.DEVICE.uppercase()}")

    var osVersion by mutableStateOf(Build.VERSION.INCREMENTAL)
        private set

    private fun property(key: String): String? =
        runCatching {
                val proc = ProcessBuilder("/system/bin/getprop", key).start()
                val text = proc.inputStream.bufferedReader().use { it.readText().trim() }
                text.takeIf { proc.waitFor() == 0 && it.isNotBlank() }
            }
            .getOrNull()

    init {
        viewModelScope.launch {
            val (name, version) =
                withContext(Dispatchers.IO) {
                    val market =
                        listOf("ro.product.odm.marketname", "ro.product.marketname")
                            .firstNotNullOfOrNull { key ->
                                property(key)?.takeUnless { it == Build.MODEL }
                            }
                    market to property("ro.mi.os.version.incremental")
                }
            if (name != null) marketName = name
            if (version != null) osVersion = version
        }
    }

    val prefs = app.getSharedPreferences("prefs", 0)
    var miuix by mutableStateOf(prefs.getBoolean("miuix", true))
        private set

    var monet by mutableStateOf(Build.VERSION.SDK_INT >= 31 && prefs.getBoolean("monet", false))
        private set

    var accentHue by mutableIntStateOf(prefs.getInt("accentHue", -1).coerceIn(-1, 359))
        private set

    fun chooseAccent(hue: Int) {
        if (hue !in -1..359 || hue == accentHue) return
        accentHue = hue
        prefs.edit { putInt("accentHue", hue) }
    }

    var pageScale by
        mutableIntStateOf(prefs.getInt("pageScale", 100).coerceIn(MIN_SCALE, MAX_SCALE))
        private set

    fun setScale(percent: Int) {
        if (percent !in MIN_SCALE..MAX_SCALE || percent == pageScale) return
        pageScale = percent
        prefs.edit { putInt("pageScale", percent) }
    }

    var themeMode by mutableIntStateOf(prefs.getInt("themeMode", 0).takeIf { it in 0..2 } ?: 0)
        private set

    fun selectThemeMode(value: Int) {
        if (value !in 0..2 || value == themeMode) return
        themeMode = value
        prefs.edit { putInt("themeMode", value) }
    }

    var swipeBack by mutableStateOf(prefs.getBoolean("swipeBack", false))
        private set

    fun useSwipeBack(on: Boolean) {
        swipeBack = on
        prefs.edit { putBoolean("swipeBack", on) }
    }

    var floating by mutableStateOf(prefs.getBoolean("floating", true))
        private set

    var blurBar by mutableStateOf(glassAvailable && prefs.getBoolean("blurBar", false))
        private set

    var glass by mutableStateOf(floating && blurBar && prefs.getBoolean("glass", false))
        private set

    private fun persistDock() {
        prefs.edit {
            putBoolean("floating", floating)
            putBoolean("blurBar", blurBar)
            putBoolean("glass", glass)
        }
    }

    fun useFloating(on: Boolean) {
        floating = on
        if (!on) glass = false
        persistDock()
    }

    fun setBlur(on: Boolean) {
        blurBar = on && glassAvailable
        if (!blurBar) glass = false
        persistDock()
    }

    fun useGlass(on: Boolean) {
        glass = on && glassAvailable
        if (glass) {
            floating = true
            blurBar = true
        }
        persistDock()
    }

    fun setDesign(mi: Boolean) {
        miuix = mi
        prefs.edit { putBoolean("miuix", mi) }
    }

    fun useMonet(on: Boolean) {
        monet = on && Build.VERSION.SDK_INT >= 31
        prefs.edit { putBoolean("monet", monet) }
    }

    var boot by mutableStateOf(prefs.getBoolean("boot", false))
    var mode by mutableStateOf("none")
    var service by mutableStateOf("未检测")
    var linked by mutableStateOf(false)
    var conflict by mutableStateOf(false)
    var ready by mutableStateOf(false)
    var templateUpdate by mutableStateOf(false)
        private set
    var showTemplateUpdate by mutableStateOf(false)

    var missingTemplates by mutableStateOf(emptyList<String>())
        private set

    fun noticeShown() {
        prefs.edit {
            putInt("templateNotice", TEMPLATE_REVISION)
            putStringSet("missingNotice", missingTemplates.toSet())
        }
    }

    suspend fun generateTemplates(fillMissing: Boolean = false) {
        api.prepare(fillMissing)
        prefs.edit { putInt("templateRevision", TEMPLATE_REVISION) }
        templateUpdate = false
        showTemplateUpdate = false
    }

    private var thermalNeedsRestore by mutableStateOf(false)
    val needsRestore get() = thermalNeedsRestore || thermalBrightness.enabled

    internal var thermalBrightness by mutableStateOf(BrightnessConfig(null))
        private set

    internal fun setThermalBrightness(enable: Boolean) {
        if (!linked || conflict || thermalBrightness.error != null || enable == thermalBrightness.enabled) return
        work {
            val state = try {
                val result = api.call("setThermalBrightness", JSONObject().put("enabled", enable)) as JSONObject
                BrightnessConfig(result).also {
                    check(it.error == null && it.enabled == enable) { "未确认亮度配置，请刷新检查" }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    refresh()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    thermalBrightness = BrightnessConfig(null)
                }
                throw e
            }
            thermalBrightness = state
            message = when {
                enable -> "已修改 ${state.count} 处亮度上限，请重启手机"
                else -> "已移除亮度覆盖，请重启手机"
            }
        }
    }

    var locked by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var edited by mutableStateOf(false)
    var message by mutableStateOf("")
    var report by mutableStateOf(emptyList<String>())

    val updates = AppUpdates(viewModelScope)

    init {
        connect()
        updates.check(automatic = true)
    }

    fun work(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "操作失败"
            } finally {
                busy = false
            }
        }
    }

    suspend fun refresh() {
        val info = api.inspect()
        service = info.service
        conflict = info.conflict
        acceptStatus(info.status)
    }

    private fun acceptStatus(data: JSONObject) {
        val nextReady = data.getBoolean("ready")
        val gaps = data.getJSONArray("missingTemplates")
        val nextMissing = List(gaps.length()) { gaps.getString(it) }
        val nextLocked = data.getBoolean("locked")
        val nextNeedsRestore = data.getBoolean("thermalNeedsRestore")
        val nextMode = data.getString("mode")
        val nextEdited = data.optBoolean("edited") && (nextReady || nextMode == "factory")
        val seen = prefs.getStringSet("missingNotice", emptySet()).orEmpty()
        val newGap = nextMissing.any { it !in seen }
        val nextTemplateUpdate = nextMissing.isNotEmpty() ||
            (nextReady && prefs.getInt("templateRevision", 0) < TEMPLATE_REVISION)
        val nextShowNotice = when {
            !nextTemplateUpdate -> false
            conflict -> showTemplateUpdate
            newGap || prefs.getInt("templateNotice", 0) < TEMPLATE_REVISION -> true
            else -> showTemplateUpdate
        }

        ready = nextReady
        missingTemplates = nextMissing
        templateUpdate = nextTemplateUpdate
        showTemplateUpdate = nextShowNotice
        locked = nextLocked
        thermalBrightness = BrightnessConfig(data.optJSONObject("thermalBrightness"))
        thermalNeedsRestore = nextNeedsRestore
        mode = nextMode
        api.mode = nextMode
        edited = nextEdited
        linked = true
        if (!newGap && seen.size != nextMissing.size) {
            prefs.edit { putStringSet("missingNotice", nextMissing.toSet()) }
        }
    }

    fun connect() = work {
        try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            linked = false
            message = "连接失败：${e.message}"
        }
    }

    private val gate = ModeGate(android.os.SystemClock::elapsedRealtime)
    var cooldownSeconds by mutableIntStateOf(0)
        private set

    val modeBlocked
        get() = busy || cooldownSeconds > 0

    val cooldownText
        get() = if (cooldownSeconds > 0) " · ${cooldownSeconds}s 后可切换" else ""

    private fun startCountdown() {
        viewModelScope.launch {
            while (true) {
                val left = gate.remainingMillis()
                cooldownSeconds = ((left + 999) / 1000).toInt()
                if (left == 0L) break
                delay((left - 1) % 1000 + 1)
            }
        }
    }

    var switchingTo by mutableStateOf<String?>(null)
        private set

    fun apply(id: String) {
        if (!linked || conflict || busy || id !in modeNames || !gate.begin(id, mode, needsRestore))
            return
        val restoreBrightness = id == "official" && thermalBrightness.enabled
        switchingTo = id
        message = ""
        work {
            var success = false
            try {
                if (!ready && id != "official" && id != "factory") {
                    generateTemplates(fillMissing = true)
                }
                val status =
                    api.call("apply", JSONObject().put("selected", id).put("withStatus", true))
                        as JSONObject
                check(status.getString("mode") == id) { "模式标识与请求不符，请检查系统配置" }
                service = status.optString("service")
                acceptStatus(status)
                check(service == "running") { "已写入，但服务未确认运行，请刷新检查" }
                success = true
                message = when {
                    restoreBrightness -> "已恢复官方温控并移除亮度覆盖，请重启手机"
                    id == "official" -> "已恢复官方温控并解除锁定"
                    else -> "已切换至 ${modeNames[id]}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    refresh()
                } catch (refreshError: CancellationException) {
                    throw refreshError
                } catch (_: Exception) {
                    linked = false
                }
                throw e
            } finally {
                switchingTo = null
                gate.finish(success)
                if (success) startCountdown()
            }
        }
    }
}
