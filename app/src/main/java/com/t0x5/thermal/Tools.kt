package com.t0x5.thermal

import androidx.compose.foundation.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.basic.TextField as MiField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val batchOperations = listOf("dec" to "解密 / 加工", "enc" to "加密")

private val batchSources = listOf("sys" to "系统配置", "mod" to "本地模板", "ext" to "外部目录")

private val batchModes = listOf("official" to "仅解密", "all" to "全部模式") + customModes

private fun batchSummary(title: String): String? =
    when (title) {
        "操作" -> "选择加解密温控"
        "来源" -> "选择温控来源"
        "加工" -> "选择加工模式"
        else -> null
    }

@Composable
private fun BatchChoice(
    glyph: ToolGlyph,
    title: String,
    options: List<Pair<String, String>>,
    value: String,
    select: (String) -> Unit,
) {
    if (!LocalMi.current) {
        Pick(title, options, value, select)
        return
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    top.yukonga.miuix.kmp.preference.WindowDropdownPreference(
        title = title,
        summary = batchSummary(title),
        items = remember(options) { options.map { it.second } },
        selectedIndex = options.indexOfFirst { it.first == value },
        startAction = { ToolIcon(glyph) },
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 17.dp),
        onExpandedChange = { if (it) focus.clearFocus() },
        onSelectedIndexChange = { select(options[it].first) },
    )
}

private data class BatchRequest(
    val src: String,
    val op: String,
    val ext: String,
    val out: String,
    val re: String,
) {
    fun arguments(): JSONObject {
        val destination = sharedDirectory(out)
        val input = if (src == "ext") sharedDirectory(ext) else ""
        require(destination != input) { "输入和输出目录不能相同" }
        if (src == "ext" && op == "dec") {
            for ((id, _) in customModes) {
                if (re == "all" || re == id) {
                    require(java.io.File(destination, id).canonicalPath != input) {
                        "加工输出目录与输入目录重合"
                    }
                }
            }
        }
        return JSONObject()
            .put("src", src)
            .put("op", op)
            .put("out", destination)
            .put("extDir", input)
            .put("remode", re)
    }
}

private const val sharedAlias = "/sdcard"

private fun sharedDirectory(value: String): String {
    val file = java.io.File(value.trim())
    require(file.isAbsolute) { "请填写绝对路径" }
    val root = android.os.Environment.getExternalStorageDirectory().canonicalFile
    val path =
        if (file.path.startsWith("$sharedAlias/"))
            java.io.File(root, file.path.removePrefix("$sharedAlias/")).canonicalPath
        else file.canonicalPath
    require(path.startsWith(root.path + java.io.File.separator)) { "请选择共享存储中的普通目录" }
    require(path.split('/').none { it.equals("Android", true) }) { "不能使用 Android 系统目录" }
    return path
}

@Composable
private fun directoryFieldModifier(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return Modifier.fillMaxWidth()
        .bringIntoViewRequester(requester)
        .onFocusChanged { state ->
            if (state.hasFocus) scope.launch { requester.bringIntoView() }
        }
}

@Composable
internal fun Tools(
    vm: Dashboard,
    openTheme: () -> Unit,
    openAbout: () -> Unit,
    openCooler: () -> Unit,
) {
    var src by rememberSaveable { mutableStateOf("sys") }
    var op by rememberSaveable { mutableStateOf("dec") }
    val extState = rememberTextFieldState()
    val hasInput by remember(extState) { derivedStateOf { extState.text.isNotBlank() } }

    val outState = rememberTextFieldState("$sharedAlias/Eclipse")
    val hasOutput by remember(outState) { derivedStateOf { outState.text.isNotBlank() } }
    var re by rememberSaveable { mutableStateOf("official") }
    var confirm by remember { mutableStateOf("") }
    val mi = LocalMi.current
    val enabled = vm.linked && !vm.busy && !vm.conflict
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (mi) 12.dp else 16.dp)
            .padding(
                top = (if (mi) 6.dp else 16.dp) + LocalTopSpace.current,
                bottom = 16.dp + LocalDockSpace.current,
            ),
        verticalArrangement = Arrangement.spacedBy(if (mi) 12.dp else 14.dp),
    ) {
        ThemeEntry(vm, openTheme)
        CoolerEntry(openCooler)
        AboutEntry(openAbout)
        if (!vm.linked) {
            Block {
                val hint = if (vm.busy) "正在连接 Root…" else "连接 Root 后可管理温控配置。"
                if (mi)
                    MiText(
                        hint,
                        Modifier.padding(20.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                else Text(hint)
            }
            return@Column
        }
        Management(vm, enabled) { confirm = it }
        Column(verticalArrangement = Arrangement.spacedBy(if (mi) 0.dp else 9.dp)) {
            if (mi) ToolHeading("批量处理")
            else
                Text(
                    "批量处理",
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            Block {
                BatchChoice(ToolGlyph.Operation, "操作", batchOperations, op) { op = it }
                BatchChoice(ToolGlyph.Source, "来源", batchSources, src) { src = it }
                if (!mi && src == "ext")
                    OutlinedTextField(
                        state = extState,
                        label = { Text("输入目录") },
                        modifier = directoryFieldModifier(),
                    )
                Reveal(op == "dec" && src != "mod") {
                    BatchChoice(ToolGlyph.Process, "加工", batchModes, re) { re = it }
                }
                val submit: @Composable () -> Unit = {
                    ActionButton(
                        "开始处理",
                        enabled && hasOutput && (src != "ext" || hasInput),
                        Modifier.fillMaxWidth().heightIn(min = if (mi) 52.dp else 48.dp),
                    ) {
                        confirm = "批量"
                    }
                }
                if (mi) {
                    Column(
                        Modifier.fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (src == "ext")
                            MiField(
                                cornerRadius = MiCorners.inset,
                                state = extState,
                                modifier = directoryFieldModifier(),
                                label = "输入目录",
                            )
                        MiField(
                            cornerRadius = MiCorners.inset,
                            state = outState,
                            modifier = directoryFieldModifier(),
                            label = "输出目录",
                        )
                        submit()
                    }
                } else {
                    OutlinedTextField(
                        state = outState,
                        label = { Text("输出目录") },
                        modifier = directoryFieldModifier(),
                    )
                    submit()
                }
                if (vm.report.isNotEmpty()) {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        contentPadding = PaddingValues(if (mi) 20.dp else 0.dp),
                    ) {
                        items(vm.report) { line ->
                            if (mi)
                                MiText(
                                    line,
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            else Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    if (confirm.isNotEmpty()) {
        val action = confirm
        val out = outState.text.toString()
        val ext = extState.text.toString()
        AppDialog(
            onDismissRequest = { confirm = "" },
            title = { Text("确认操作") },
            text = {
                Text(
                    when (action) {
                        "锁定" -> if (vm.locked) "解除配置保护？" else "同时锁定温控配置和已开启的亮度覆盖文件。恢复官方温控时会自动解锁并移除亮度覆盖。"
                        "生成" -> "将从原厂配置生成模板，替换已有的本地模板及其编辑。不切换当前模式。"
                        else -> "写入 $out，已有同名文件将被覆盖。"
                    }
                )
            },
            dismissButton = { DialogCancel(onClick = { confirm = "" }) { Text("取消") } },
            confirmButton = {
                DialogConfirm(
                    onClick = {
                        confirm = ""
                        vm.work {
                            when (action) {
                                "锁定" -> {
                                    vm.api.call("lock", JSONObject().put("enabled", !vm.locked))
                                    vm.refresh()
                                    vm.message = "锁定偏好已更新"
                                }
                                "生成" -> {
                                    vm.generateTemplates()
                                    vm.refresh()
                                    vm.message = "已生成四套模板"
                                }
                                else -> {
                                    val request = BatchRequest(src, op, ext, out, re)
                                    val result =
                                        withContext(Dispatchers.IO) {
                                            vm.api.call("batch", request.arguments()) as JSONObject
                                        }
                                    val lines = result.getJSONArray("lines")
                                    vm.report = List(lines.length()) { lines.getString(it) }
                                    vm.message =
                                        if (result.getBoolean("ok")) "处理完成" else "部分任务失败，请查看日志"
                                }
                            }
                        }
                    }
                ) {
                    Text("确认")
                }
            },
        )
    }
}
