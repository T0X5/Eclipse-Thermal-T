package com.eclipse.thermal

import android.content.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

private const val legacyHome = "/data/adb/eclipse-md3"
private const val moduleEnabled =
    "[ -d /data/adb/modules/Eclipse ] && [ ! -e /data/adb/modules/Eclipse/disable ] && [ ! -e /data/adb/modules/Eclipse/remove ]"
private const val guard =
    "if $moduleEnabled; then echo '请先停用 Eclipse 模块并重启，再使用独立版写入' >&2; exit 4; fi"
private val gate = Mutex()
private val writes = setOf(
    "apply", "save", "frequency", "lock", "batch", "fillTemplates", "removeChargeControl",
    "setThermalBrightness",
)
private val invalidateHardware = setOf("frequency", "apply", "save", "status", "removeChargeControl")

class Api(context: Context) {
    private val bin = context.applicationInfo.nativeLibraryDir + "/libeclipse.so"
    private val parent = context.noBackupFilesDir.absolutePath
    private val home = "$parent/Eclipse-thermal"
    private val migrate =
        android.os.Process.myUserHandle() == android.os.UserHandle.getUserHandleForUid(0)
    private var initialized = false
    private val env = "export ECLIPSE_DATA_DIR='$home'; umask 022; "

    private fun initializeStorage(): String {
        val migrateLegacy =
            if (!migrate) ""
            else
                $$"""
            old='$$legacyHome'
            if [ -L "$old" ]; then echo '旧模板目录不能是链接' >&2; exit 1; fi
            if [ -d "$old" ]; then
                invalid=$(find "$old" ! -type f ! -type d -print) || exit 1
                [ -z "$invalid" ] || { echo '旧模板中存在特殊文件，已保留原目录' >&2; exit 1; }
                if [ ! -e "$dst" ]; then
                    tmp=$(mktemp -d '$$parent/.Eclipse-thermal.XXXXXX') || exit 1
                    trap 'rm -rf "$tmp"' EXIT
                    /system/bin/toybox cp -RP "$old/." "$tmp/" || exit 1
                    /system/bin/toybox diff -qr "$old" "$tmp" || { echo '模板迁移校验失败' >&2; exit 1; }
                    chmod 700 "$tmp" || exit 1
                    /system/bin/toybox mv -T "$tmp" "$dst" || exit 1
                    trap - EXIT
                fi
                /system/bin/toybox diff -qr "$old" "$dst" || { echo '新旧模板不一致，未覆盖或删除' >&2; exit 1; }
                rm -rf "$old" || exit 1
            fi
        """
                    .trimIndent()
        return $$"""
            dst='$$home'
            [ -d '$$parent' ] && [ ! -L '$$parent' ] && [ ! -L "$dst" ] || { echo '应用私有目录不可用' >&2; exit 1; }
            $$migrateLegacy
            mkdir -p "$dst" && chmod 700 "$dst" || exit 1
        """
            .trimIndent() + "\n"
    }

    @Volatile var mode = "none"

    private suspend fun run(cmd: String, input: String = ""): String =
        withContext(Dispatchers.IO) {
            val setup = if (initialized) "" else initializeStorage()
            val p = ProcessBuilder("su", "-c", env + setup + cmd).start()
            try {
                val out = async { p.inputStream.bufferedReader().use { it.readText() } }
                val err = async { p.errorStream.bufferedReader().use { it.readText() } }
                val writer = async {
                    runCatching { p.outputStream.bufferedWriter().use { it.write(input) } }
                }
                if (!p.waitFor(90, TimeUnit.SECONDS)) error("操作超时，请刷新后检查")
                val text = out.await().trim()
                val detail = err.await().trim()
                if (p.exitValue() != 0)
                    error(
                        runCatching { JSONObject(text.substringAfterLast('\n')).getString("error") }
                            .getOrNull() ?: detail.take(400).ifEmpty { "Root 未授权或操作失败" }
                    )
                writer.await().getOrThrow()
                initialized = true
                text
            } finally {
                p.destroyForcibly()
            }
        }

    data class Inspection(val service: String, val conflict: Boolean, val status: JSONObject)

    suspend fun inspect(): Inspection =
        gate.withLock {
            val info =
                run(
                        """
        [ "${'$'}(id -u)" = 0 ] || exit 1
        service=${'$'}(getprop init.svc.mi_thermald)
        echo "${'$'}{service:-unknown}"
        if $moduleEnabled; then echo module; else echo standalone; fi
        printf '%s' '{"action":"status"}' | '$bin' ui
    """
                            .trimIndent()
                    )
                    .lines()
                    .takeLast(3)
            check(info.size == 3 && (info[1] == "module" || info[1] == "standalone")) {
                "设备状态读取不完整"
            }
            hardware = null
            Inspection(info[0], info[1] == "module", JSONObject(info[2]).getJSONObject("data"))
        }

    suspend fun prepare(fillMissing: Boolean = false) =
        gate.withLock {
            run(
                """
        $guard
        set -e
        [ -d /mi_ext ] || [ -d /dev/mi_display ] || { echo '仅适用于小米 / 红米设备' >&2; exit 1; }
        [ -d /data/vendor/thermal/config ] || { echo '找不到温控目录' >&2; exit 1; }
        d=${'$'}(getprop ro.product.device)
        case "${'$'}d" in ''|.*|*[!a-zA-Z0-9_.-]*) exit 1;; esac
        cd '$home'
        src=/odm/etc; [ -f /odm/etc/thermal-normal.conf ] || src=/vendor/etc
        tmp=${'$'}(mktemp -d .new.XXXXXX)
        trap 'rm -rf "${'$'}tmp"' EXIT
        '$bin' build "${'$'}src" "${'$'}tmp"
        for m in cool pro extreme danger; do [ -f "${'$'}tmp/${'$'}m/thermal-normal.conf" ] || exit 1; done
        if [ "$fillMissing" = true ]; then
            printf '{"action":"fillTemplates","stage":"%s"}' "${'$'}tmp" | '$bin' ui
            exit ${'$'}?
        fi
        old="${'$'}tmp.previous"
        if [ -e "${'$'}old" ]; then exit 1; fi
        if [ -d "${'$'}d" ]; then mv "${'$'}d" "${'$'}old"; fi
        if ! mv "${'$'}tmp" "${'$'}d"; then
            if [ -d "${'$'}old" ]; then mv "${'$'}old" "${'$'}d"; fi
            exit 1
        fi
        rm -rf "${'$'}old"
    """
                    .trimIndent()
            )
        }

    private var hardware: String? = null
    private var sampledAt = 0L

    suspend fun call(action: String, args: JSONObject = JSONObject()): Any =
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (
                    action == "hardware" &&
                        android.os.SystemClock.elapsedRealtime() - sampledAt < 15000L
                ) {
                    hardware?.let {
                        return@withLock JSONObject(it)
                    }
                }
                if (action in invalidateHardware) hardware = null
                val mutating = action in writes
                val prefix = if (mutating) "$guard; " else ""
                val r =
                    JSONObject(
                        run(
                            prefix + "'$bin' ui",
                            args.put("mode", mode).put("action", action).toString(),
                        )
                    )
                if (r.has("error")) error(r.getString("error"))
                val result = r.get("data")
                if (action == "hardware") {
                    hardware = result.toString()
                    sampledAt = android.os.SystemClock.elapsedRealtime()
                }
                result
            }
        }

    suspend fun boot() = gate.withLock { run("$guard; '$bin' boot") }
}

class Boot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (
            i.action != Intent.ACTION_BOOT_COMPLETED ||
                !c.getSharedPreferences("prefs", 0).getBoolean("boot", false)
        )
            return
        val token = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Api(c).boot()
            } catch (e: Exception) {
                android.util.Log.w("EclipseBoot", "开机检查失败", e)
            } finally {
                token.finish()
            }
        }
    }
}
