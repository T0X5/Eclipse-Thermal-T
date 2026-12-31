@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.t0x5.thermal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject

private val editorScenes = listOf("all" to "全部场景", "daily" to "日用", "game" to "游戏", "bench" to "跑分")

@Composable
internal fun ConfigCard(subtitle: String, filename: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (LocalMi.current) {
        MiSection {
            top.yukonga.miuix.kmp.basic.BasicComponent(
                title = filename,
                summary = subtitle,
                onClick = onClick,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                endActions = { MiNext() },
            )
        }
        return
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MaterialFileIcon()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium)
                Text(
                    filename,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("▾", style = MaterialTheme.typography.titleMedium, color = colors.primary)
        }
    }
}

private suspend fun Api.editorFiles(source: String, scene: String): List<String> {
    val files = call("list", JSONObject().put("source", source).put("scene", scene)) as JSONArray
    return List(files.length()) { files.getString(it) }.sortedBy { it != "thermal-normal.conf" }
}

@Composable
private fun FilePanel(
    api: Api,
    sources: List<Pair<String, String>>,
    src: String,
    sc: String,
    file: String,
    close: () -> Unit,
    pick: (String, String, String) -> Unit,
) {
    var source by remember { mutableStateOf(src) }
    var scene by remember { mutableStateOf(sc) }
    var names by remember(source, scene) { mutableStateOf<List<String>?>(null) }
    var error by remember(source, scene) { mutableStateOf("") }
    LaunchedEffect(source, scene) {
        try {
            names = api.editorFiles(source, scene)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "读取失败"
        }
    }
    ConfigFilePicker(
        sources,
        editorScenes,
        source,
        scene,
        file.takeIf { source == src },
        names,
        error,
        { source = it },
        { scene = it },
        close,
    ) { name ->
        pick(source, scene, name)
    }
}

class TextActions {
    var full by mutableStateOf(false)
    var save by mutableStateOf<(() -> Unit)?>(null)
    var undo by mutableStateOf<(() -> Unit)?>(null)
    var reload by mutableStateOf<(() -> Unit)?>(null)
}

private data class OpenFile(
    val source: String,
    val scene: String,
    val name: String,
    val text: String,
)

@Composable
fun Editor(mode: String, api: Api, actions: TextActions, onDirty: (Boolean) -> Unit) {
    val template = remember(mode) { customModes.any { it.first == mode } }
    val sources =
        remember(template) {
            listOf("config" to "系统配置", "module" to "本地模板").take(if (template) 2 else 1)
        }
    val targets =
        remember(template) {
            listOf("sys" to "系统配置", "mod" to "本地模板", "both" to "系统和模板").take(if (template) 3 else 1)
        }
    var current by remember { mutableStateOf<OpenFile?>(null) }
    val doc = current
    var target by remember { mutableStateOf("sys") }
    var panel by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    var headers by remember { mutableStateOf(emptyList<Pair<String, Int>>()) }
    val searchState = rememberTextFieldState()
    var warning by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    var searchRequest by remember { mutableIntStateOf(0) }
    var editor by remember { mutableStateOf<SmoothConfigText?>(null) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    var lines by remember { mutableIntStateOf(0) }
    val reportDirty by rememberUpdatedState(onDirty)
    var dirty by remember { mutableStateOf(false) }
    fun setDirty(value: Boolean) {
        if (dirty == value) return
        dirty = value
        reportDirty(value)
    }
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun task(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                warning = e.message ?: "操作失败"
            } finally {
                busy = false
            }
        }
    }
    suspend fun load(src: String, sc: String, name: String, initial: JSONObject? = null) {
        val raw =
            initial
                ?: api.call(
                    "load",
                    JSONObject().put("file", name).put("source", src).put("raw", true),
                ) as JSONObject
        val text = raw.getString("rawText")
        editor = null
        current = OpenFile(src, sc, name, text)
        setDirty(false)
        target = if (src == "module") "mod" else "sys"
        generation++
        searching = false
        searchState.edit { replace(0, length, "") }
        jump = false
    }
    fun open(src: String, sc: String, name: String) {
        val action: () -> Unit = { task { load(src, sc, name) } }
        if (dirty) pending = action else action()
    }
    fun showSaveDialog() {
        keyboard?.hide()
        saving = true
    }
    val typing = WindowInsets.isImeVisible
    val full = actions.full
    val focus = LocalFocusManager.current
    DisposableEffect(actions) { onDispose { actions.full = false } }
    DisposableEffect(actions, dirty, busy, doc) {
        actions.save = if (dirty && !busy) ::showSaveDialog else null
        actions.undo =
            if (dirty && !busy) ({ editor?.onTextContextMenuItem(android.R.id.undo) }) else null
        actions.reload =
            if (doc != null && !busy) ({ open(doc.source, doc.scene, doc.name) }) else null
        onDispose {
            actions.reload = null
            actions.undo = null
            actions.save = null
        }
    }
    BackHandler(searching || full || busy) {
        when {
            typing -> keyboard?.hide()
            searching -> searching = false
            !busy -> {
                editor?.clearFocus()
                focus.clearFocus()
                actions.full = false
            }
        }
    }
    LaunchedEffect(Unit) {
        reportDirty(dirty)
        task {
            val first = api.call("openEditor") as JSONObject
            if (first.has("file")) load("config", "all", first.getString("file"), first)
        }
    }
    fun locate(start: Int) {
        val v = editor ?: return
        v.stopMotion()
        focus.clearFocus()
        v.clearFocus()
        keyboard?.hide()
        v.post {
            if (v !== editor || !v.isAttachedToWindow) return@post
            val layout = v.layout ?: return@post
            val index = start.coerceIn(0, v.length())
            val y = layout.getLineTop(layout.getLineForOffset(index))
            v.scrollTo(0, y.coerceIn(0, v.maxScrollY()))
        }
    }
    fun find(forward: Boolean) {
        val query = searchState.text.toString()
        if (query.isEmpty()) return
        val v = editor ?: return
        v.stopMotion()
        val content = v.documentText()
        val searchGeneration = generation
        val request = ++searchRequest
        val start = minOf(v.selectionStart, v.selectionEnd).coerceAtLeast(0)
        val end = maxOf(v.selectionStart, v.selectionEnd).coerceAtLeast(0)
        scope.launch {
            val pos = withContext(Dispatchers.Default) {
                if (forward) {
                    val next = content.indexOf(query, end, true)
                    if (next < 0 && end > 0) content.indexOf(query, 0, true) else next
                } else {
                    val previous = content.lastIndexOf(query, start - 1, true)
                    if (previous < 0 && start <= content.length - query.length)
                        content.lastIndexOf(query, content.length, true)
                    else previous
                }
            }
            if (editor !== v || generation != searchGeneration || request != searchRequest ||
                searchState.text.toString() != query || v.documentText() != content ||
                pos >= 0 && pos + query.length > v.length()
            ) return@launch
            if (pos < 0) warning = "没有匹配内容"
            else {
                v.setSelection(pos, pos + query.length)
                v.bringPointIntoView(pos)
                keyboard?.hide()
            }
        }
    }
    val miEditor = LocalMi.current
    val toolbarInk = if (miEditor) miInk() else colors.onSurfaceVariant
    val compact = typing || full
    val gutter = if (compact) 6.dp else if (miEditor) 12.dp else 16.dp
    Column(
        Modifier.fillMaxSize()
            .padding(bottom = LocalDockSpace.current)
            .padding(horizontal = gutter)
            .padding(top = LocalTopSpace.current + (if (miEditor && !compact) 6.dp else 0.dp))
    ) {
        if (!compact)
            ConfigCard(
                "${sources.toMap()[doc?.source?:"config"]}  /  ${editorScenes.toMap()[doc?.scene?:"all"]}",
                doc?.name ?: "选择配置文件",
            ) {
                if (!busy) {
                    focus.clearFocus()
                    panel = true
                }
            }
        Spacer(Modifier.height(if (compact) 4.dp else 10.dp))
        Surface(
            shape = if (miEditor) MiCorners.cardShape else RoundedCornerShape(22.dp),
            color = colors.surfaceContainer,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(
                            start = if (miEditor && !compact && !searching) 6.dp else 12.dp,
                            end = 4.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (searching) {
                        val requester = remember { androidx.compose.ui.focus.FocusRequester() }
                        IconButton(
                            onClick = {
                                searching = false
                                keyboard?.hide()
                            }
                        ) {
                            Text("×", style = MaterialTheme.typography.titleLarge)
                        }
                        BasicTextField(
                            state = searchState,
                            modifier = Modifier.weight(1f).focusRequester(requester),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle =
                                MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            decorator = { field ->
                                Box {
                                    if (searchState.text.isEmpty())
                                        Text("查找文本", color = colors.onSurfaceVariant)
                                    field()
                                }
                            },
                        )
                        LaunchedEffect(Unit) { requester.requestFocus() }
                        IconButton(onClick = { find(false) }) {
                            Text("↑", style = MaterialTheme.typography.titleLarge)
                        }
                        IconButton(onClick = { find(true) }) {
                            Text("↓", style = MaterialTheme.typography.titleLarge)
                        }
                    } else {
                        if (compact) {
                            Text(
                                doc?.name ?: "配置编辑",
                                Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (dirty)
                                TextButton(enabled = !busy, onClick = ::showSaveDialog) {
                                    Text("保存")
                                }
                        } else {
                            Box {
                                TextButton(
                                    onClick = {
                                        focus.clearFocus()
                                        editor?.clearFocus()
                                        keyboard?.hide()
                                        headers = editor?.sectionHeaders().orEmpty()
                                        jump = true
                                    },
                                    enabled = doc != null && !busy,
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                ) {
                                    Text("区域  ▾")
                                }
                                if (miEditor)
                                    MiPopup(
                                        jump,
                                        headers.map { it.first },
                                        false,
                                        { jump = false },
                                    ) { idx ->
                                        jump = false
                                        locate(headers[idx].second)
                                    }
                                else
                                    DropdownMenu(
                                        expanded = jump,
                                        onDismissRequest = { jump = false },
                                        modifier =
                                            Modifier.widthIn(max = 300.dp)
                                                .heightIn(max = 248.dp),
                                    ) {
                                        if (headers.isEmpty())
                                            DropdownMenuItem(
                                                text = { Text("没有区域标题") },
                                                enabled = false,
                                                onClick = {},
                                            )
                                        headers.forEach { (name, pos) ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        name,
                                                        fontFamily = FontFamily.Monospace,
                                                        style =
                                                            MaterialTheme.typography.bodyMedium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                onClick = {
                                                    jump = false
                                                    locate(pos)
                                                },
                                            )
                                        }
                                    }
                            }
                            Text(
                                "$lines 行",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                        }
                        IconButton(onClick = { searching = true }, enabled = doc != null && !busy) {
                            Canvas(Modifier.size(21.dp).semantics { contentDescription = "查找" }) {
                                drawCircle(
                                    toolbarInk,
                                    size.width * .31f,
                                    Offset(size.width * .41f, size.height * .41f),
                                    style = Stroke((if (miEditor) 2.4.dp else 2.dp).toPx()),
                                )
                                drawLine(
                                    toolbarInk,
                                    Offset(size.width * .64f, size.height * .64f),
                                    Offset(size.width * .91f, size.height * .91f),
                                    (if (miEditor) 2.4.dp else 2.dp).toPx(),
                                    StrokeCap.Round,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                actions.full = !full
                                keyboard?.hide()
                                editor?.clearFocus()
                                focus.clearFocus()
                            }
                        ) {
                            Canvas(
                                Modifier.size(21.dp).semantics {
                                    contentDescription = if (full) "退出全屏" else "全屏编辑"
                                }
                            ) {
                                val u = size.width / 20f
                                for (x in listOf(1, -1)) for (y in listOf(1, -1)) {
                                    val v = if (full) 3f else 8f
                                    val sign = if (full) 1 else -1
                                    val p = center + Offset(x * v * u, y * v * u)
                                    drawLine(
                                        toolbarInk,
                                        p,
                                        p + Offset(sign * x * 5 * u, 0f),
                                        (if (miEditor) 2.4.dp else 2.dp).toPx(),
                                        StrokeCap.Round,
                                    )
                                    drawLine(
                                        toolbarInk,
                                        p,
                                        p + Offset(0f, sign * y * 5 * u),
                                        (if (miEditor) 2.4.dp else 2.dp).toPx(),
                                        StrokeCap.Round,
                                    )
                                }
                            }
                        }
                        Box {
                            IconButton(
                                onClick = {
                                    keyboard?.hide()
                                    more = true
                                },
                                enabled = doc != null && !busy,
                            ) {
                                Canvas(
                                    Modifier.size(24.dp).semantics { contentDescription = "更多操作" }
                                ) {
                                    for (i in -1..1) drawCircle(
                                        colors.onSurface,
                                        2.dp.toPx(),
                                        center + Offset(0f, i * 7.dp.toPx()),
                                    )
                                }
                            }
                            if (doc != null) {
                                val options = listOf("撤销", "重做", "另存到…", "重新读取")
                                fun select(index: Int) {
                                    more = false
                                    when (index) {
                                        0 -> editor?.onTextContextMenuItem(android.R.id.undo)
                                        1 -> editor?.onTextContextMenuItem(android.R.id.redo)
                                        2 -> showSaveDialog()
                                        3 -> open(doc.source, doc.scene, doc.name)
                                    }
                                }
                                if (miEditor) {
                                    MiPopup(more, options, true, { more = false }, ::select)
                                } else
                                    DropdownMenu(
                                        expanded = more,
                                        onDismissRequest = { more = false },
                                    ) {
                                        options.forEachIndexed { index, label ->
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = { select(index) },
                                            )
                                        }
                                    }
                            }
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!miEditor)
                    HorizontalDivider(
                        Modifier.padding(horizontal = 14.dp),
                        color = colors.outlineVariant.copy(alpha = .65f),
                    )
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    if (doc == null) {
                        Box(contentAlignment = Alignment.Center) {
                            if (!busy) TextButton(onClick = { panel = true }) { Text("选择配置文件") }
                        }
                    } else
                        key(generation) {
                            val editorDensity = androidx.compose.ui.platform.LocalDensity.current
                            val fontPx = with(editorDensity) { 13.sp.toPx() }
                            val titleColor = colors.primary.toArgb()
                            val keyColor = colors.tertiary.toArgb()
                            val ink = colors.onSurface.toArgb()
                            val hintColor = colors.onSurfaceVariant.toArgb()
                            val mark = colors.primary.copy(alpha = .28f).toArgb()
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    val opened = generation
                                    SmoothConfigText(ctx).apply {
                                        background = null
                                        gravity =
                                            android.view.Gravity.TOP or android.view.Gravity.START
                                        inputType =
                                            android.text.InputType.TYPE_CLASS_TEXT or
                                                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                                                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                                        imeOptions =
                                            android.view.inputmethod.EditorInfo
                                                .IME_FLAG_NO_EXTRACT_UI or
                                                android.view.inputmethod.EditorInfo
                                                    .IME_FLAG_NO_PERSONALIZED_LEARNING
                                        typeface = android.graphics.Typeface.MONOSPACE
                                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, fontPx)
                                        setLineSpacing(0f, 1.18f)
                                        val px = editorDensity.density
                                        setPadding(
                                            (14 * px).toInt(),
                                            ((if (miEditor) 5 else 12) * px).toInt(),
                                            (14 * px).toInt(),
                                            (12 * px).toInt(),
                                        )
                                        setHorizontallyScrolling(false)
                                        isVerticalScrollBarEnabled = true
                                        isSaveEnabled = false
                                        hint = "空配置占位 · 可直接输入文本"
                                        bindDocument(doc.text) { changed, count ->
                                            if (opened == generation) {
                                                lines = count
                                                setDirty(changed)
                                            }
                                        }
                                        setSelection(0)
                                        setSelectAllOnFocus(false)
                                        editor = this
                                    }
                                },
                                update = { v ->
                                    v.onEditorTap = if (full) null else ({ actions.full = true })
                                    v.expandedLayout(full)
                                    v.syntaxColors(titleColor, keyColor, hintColor)
                                    if (v.currentTextColor != ink) v.setTextColor(ink)
                                    if (v.currentHintTextColor != hintColor)
                                        v.setHintTextColor(hintColor)
                                    if (v.highlightColor != mark) v.highlightColor = mark
                                    if (v.isEnabled == busy) {
                                        if (busy) v.stopMotion()
                                        v.isEnabled = !busy
                                    }
                                },
                            )
                        }
                }
            }
        }
    }
    if (panel)
        FilePanel(
            api,
            sources,
            doc?.source ?: "config",
            doc?.scene ?: "all",
            doc?.name.orEmpty(),
            { panel = false },
        ) { src, sc, name ->
            panel = false
            open(src, sc, name)
        }
    pending?.let { action ->
        AppDialog(
            onDismissRequest = { pending = null },
            title = { Text("放弃未保存的修改？") },
            confirmButton = {
                DialogCancel(
                    onClick = {
                        pending = null
                        action()
                    }
                ) {
                    Text("放弃")
                }
            },
            dismissButton = { DialogCancel(onClick = { pending = null }) { Text("继续编辑") } },
        )
    }
    if (saving && doc != null) {
        var destination by
            remember(generation, template) { mutableStateOf(if (template) target else "sys") }
        fun confirmSave() {
            saving = false
            val view = editor ?: return
            val data = view.documentText()
            val dest = destination
            task {
                val result =
                    api.call(
                        "save",
                        JSONObject()
                            .put("source", doc.source)
                            .put("file", doc.name)
                            .put("where", dest)
                            .put("rawText", data)
                            .put("expectedText", doc.text),
                    ) as JSONObject
                val sysChanged = result.optInt("sys", 0) > 0
                val modChanged = result.optInt("mod", 0) > 0
                target = dest
                current =
                    doc.copy(
                        text = data,
                        source =
                            when (dest) {
                                "sys" -> "config"
                                "mod" -> "module"
                                else -> doc.source
                            },
                    )
                view.markSaved(data)
                val savedText =
                    when {
                        dest == "mod" ->
                            if (modChanged) "已保存到本地模板" else "内容未变化，无需保存"
                        dest == "both" && sysChanged -> "已保存到系统和模板，已重启温控服务"
                        dest == "both" ->
                            if (modChanged) "系统配置无变化，已保存到本地模板" else "内容未变化，无需保存"
                        sysChanged -> "已保存到系统配置，已重启温控服务"
                        else -> "系统配置无变化，无需重启"
                    }
                android.widget.Toast.makeText(
                        context,
                        savedText,
                        android.widget.Toast.LENGTH_LONG,
                    )
                    .show()
            }
        }
        if (miEditor) {
            MiSaveSheet(
                filename = doc.name,
                source = if (doc.source == "module") "本地模板" else "系统配置",
                lines = lines,
                targets = targets,
                destination = destination,
                onSelect = { destination = it },
                onDismiss = { saving = false },
                onSave = ::confirmSave,
            )
        } else {
            AppDialog(
                onDismissRequest = { saving = false },
                title = { Text("保存温控配置") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(doc.name)
                        Pick("写入位置", targets, destination) { destination = it }
                        Text(
                            if (lines == 0) "将覆盖为空配置。" else "将覆盖目标中的同名文件，请确认温控参数和格式。",
                            color = colors.error,
                        )
                        Text(
                            if (destination != "mod")
                                "写入系统配置后若有改动将自动重启 mi_thermald 使其生效；内容未变化时不重启。"
                            else
                                "仅更新本地模板，下次应用该模式时生效，不重启温控服务。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = { DialogConfirm(onClick = ::confirmSave) { Text("确认保存") } },
                dismissButton = { DialogCancel(onClick = { saving = false }) { Text("取消") } },
            )
        }
    }
    warning?.let { msg ->
        AppDialog(
            onDismissRequest = { warning = null },
            text = { Text(msg) },
            confirmButton = { DialogCancel(onClick = { warning = null }) { Text("知道了") } },
        )
    }
}
