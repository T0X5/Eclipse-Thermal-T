package com.eclipse.thermal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import kotlin.math.roundToLong
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiButtons
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Card as MiCard
import top.yukonga.miuix.kmp.basic.IconButton as MiIconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.basic.TextButton as MiButton
import top.yukonga.miuix.kmp.basic.Slider as MiSlider
import top.yukonga.miuix.kmp.basic.SliderDefaults as MiSliderDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.TemperatureConversion
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.window.WindowListPopup

private val scenes = listOf("daily" to "日用", "game" to "游戏", "bench" to "跑分", "all" to "全部")
private val scopes = listOf("sys" to "系统", "mod" to "本地模板", "both" to "系统与模板")
private val temperature = Regex("[0-9]+([.][0-9]{1,3})?")

private fun milli(s: String): Int? {
    if (s.length in 1..6 && s.all { it in '0'..'9' }) return s.toInt() * 1000
    return runCatching {
            require(s.matches(temperature))
            BigDecimal(s).movePointRight(3).intValueExact()
        }
        .getOrNull()
}

private class Tier(
    high: String = "15",
    low: String = "10",
    value: String = "",
    val originalTarget: String = value,
) {
    var trig by mutableStateOf(high)
    var clr by mutableStateOf(low)
    var target by mutableStateOf(value)

    fun duplicate() = Tier(trig, clr, target, originalTarget)

    fun json(label: String): JSONObject {
        val high = milli(trig) ?: error("$label：请填写触发温度（℃）")
        val low = milli(clr) ?: error("$label：请填写解除温度（℃）")
        require(low < high) { "$label：解除温度应低于触发温度" }
        return JSONObject().put("trig", high.toString()).put("clr", low.toString())
    }
}

private class Limit(
    val id: String,
    val name: String,
    val cores: List<Int>,
    val choices: List<Pair<String, String>>,
) {
    val tiers = mutableStateListOf(Tier())
    val sortedChoices = choices.sortedBy { it.second.substringBefore(' ').toDoubleOrNull() ?: 0.0 }
    val choiceIndices = buildMap {
        for (index in sortedChoices.indices.reversed()) put(sortedChoices[index].first, index)
    }
    val labels = choices.asReversed().toMap()

    fun restore(originals: List<Tier>) {
        tiers.clear()
        if (originals.isEmpty()) tiers.add(Tier()) else tiers.addAll(originals.map(Tier::duplicate))
    }
}

private fun limits(hw: JSONObject): List<Limit> {
    val clusters = hw.getJSONArray("clusters")
    val lists = hw.getJSONObject("lists")
    val members = hw.getJSONObject("cores")
    return (0..clusters.length()).map { i ->
        val gpu = i == clusters.length()
        val id = if (gpu) "gpu" else clusters.getString(i)
        val title =
            when {
                gpu -> "GPU"
                clusters.length() == 1 -> "核心"
                i == 0 -> "小核"
                i == clusters.length() - 1 -> "大核"
                clusters.length() == 3 -> "中核"
                else -> "中核 $i"
            }
        val cores = members.optJSONArray(id) ?: JSONArray()
        val values = lists.optJSONArray(id) ?: JSONArray()
        val choices =
            List(values.length()) { j ->
                val entry = if (gpu) values.getJSONObject(j) else null
                val raw = entry?.getString("freq") ?: values.getString(j)
                val n = raw.toDouble()
                val mhz = (n / (if (gpu && n > 10000000) 1000000 else 1000)).roundToLong()
                (entry?.getInt("idx")?.toString() ?: raw) to "$mhz MHz"
            }
        Limit(id, title, List(cores.length()) { cores.getInt(it) }, choices)
    } + Limit("boost", "Boost", emptyList(), listOf("0" to "不限制", "1" to "启用限制"))
}

private data class Destination(
    val scene: String = "daily",
    val where: String = "sys",
    val file: String = "",
) {
    val sceneName = scenes.first { it.first == scene }.second
    val scopeName = scopes.first { it.first == where }.second
}

private data class FileList(val system: Set<String>, val module: Set<String>) {
    val names =
        (system + module).sortedWith(
            compareBy<String> { it != "thermal-normal.conf" }.thenBy { it }
        )

    fun selected(file: String): FileList {
        if (file.isEmpty()) return this
        fun match(names: Set<String>) = if (file in names) setOf(file) else emptySet()
        return FileList(match(system), match(module))
    }
}

private suspend fun inventory(
    api: Api,
    dest: Destination,
    load: Boolean = false,
): Pair<FileList, JSONObject?> {
    val request = JSONObject().put("scene", dest.scene).put("where", dest.where)
    if (load) request.put("file", dest.file)
    val result = api.call("inventory", request) as JSONObject
    fun names(key: String): Set<String> {
        val values = result.getJSONArray(key)
        return buildSet { repeat(values.length()) { add(values.getString(it)) } }
    }
    return FileList(names("sys"), names("mod")) to result.optJSONObject("loaded")
}

private suspend fun fileList(api: Api, dest: Destination) = inventory(api, dest).first

private data class WriteItem(val title: String, val value: String, val detail: String)
private data class WritePreview(val args: JSONObject, val items: List<WriteItem>, val count: String)

@Composable
private fun WriteSummary(dest: Destination, preview: WritePreview) {
    val c = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = c.secondaryContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${dest.sceneName}场景 · ${dest.scopeName}", style = type.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(dest.file.ifEmpty { "全部匹配文件" } + " · ${preview.count}", style = type.bodySmall)
            }
        }
        Text("写入明细 · ${preview.items.size} 项", Modifier.padding(start = 4.dp), style = type.labelLarge, color = c.primary)
        Surface(shape = RoundedCornerShape(18.dp), color = c.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                preview.items.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = c.outlineVariant)
                    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.title, style = type.labelLarge, color = c.onSurfaceVariant)
                        Text(item.value, style = type.titleMedium, fontWeight = FontWeight.SemiBold, color = c.primary)
                        Text(item.detail, style = type.bodySmall, color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private class PerfDraft(val devices: List<Limit>) {
    var lock by mutableStateOf(Tier())
    var cores by mutableStateOf(emptySet<Int>())

    fun resetLock() {
        cores = emptySet()
        lock = Tier()
    }

    fun preview(
        dest: Destination,
        files: FileList,
        touched: List<Limit>,
        ttj: Int?,
    ): WritePreview {
        val names = files.names
        require(names.isNotEmpty() && (dest.file.isEmpty() || dest.file in names)) { "请重新选择配置文件" }
        val conf = JSONObject()
        val lines = mutableListOf<WriteItem>()
        val args =
            JSONObject()
                .put("file", dest.file)
                .put("scene", dest.scene)
                .put("where", dest.where)
                .put("conf", conf)
        for (d in touched) {
            val values = JSONArray()
            d.tiers.forEachIndexed { i, t ->
                val label = "${d.name} 第 ${i + 1} 档"
                val original =
                    d.id != "boost" &&
                        t.target == t.originalTarget &&
                        t.target.isNotEmpty() &&
                        t.target.all { it in '0'..'9' }
                require(original || t.target in d.labels) { "$label：请选择限制值" }
                values.put(t.json(label).put("target", t.target))
                lines.add(WriteItem(label, d.display(t.target), "触发 ${t.trig} ℃ · 解除 ${t.clr} ℃"))
            }
            conf.put(d.id, values)
        }
        if (cores.isNotEmpty()) {
            require(devices.any { d -> d.cores.any { it !in cores } }) { "请至少保留一个运行核心" }
            val sortedCores = cores.sorted()
            args.put("ccc", lock.json("锁核").put("cores", JSONArray(sortedCores)))
            lines.add(WriteItem("锁核", sortedCores.joinToString { "CPU $it" }, "触发 ${lock.trig} ℃ · 解除 ${lock.clr} ℃"))
        }
        if (ttj != null) {
            args.put("ttj", ttj)
            lines.add(WriteItem("TTJ 调节", "$ttj ℃", "CPU 目标温度墙"))
        }
        require(lines.isNotEmpty()) { "请至少选择一项限制" }
        val selected = files.selected(dest.file)
        val count = if (dest.where == "both")
            "系统 ${selected.system.size} 个，模板 ${selected.module.size} 个"
        else "${selected.names.size} 个文件"
        return WritePreview(args, lines, count)
    }
}

@Composable
private fun PerfLoading(modifier: Modifier = Modifier) {
    if (LocalMi.current) top.yukonga.miuix.kmp.basic.LinearProgressIndicator(modifier)
    else LinearProgressIndicator(modifier)
}

@Composable
private fun MiChoice(
    title: String,
    active: Boolean,
    modifier: Modifier,
    enabled: Boolean = true,
    click: () -> Unit,
) {
    MiButton(
        cornerRadius = MiCorners.inset,
        text = title,
        onClick = click,
        modifier = modifier.semantics { selected = active },
        enabled = enabled,
        minWidth = 0.dp,
        minHeight = 40.dp,
        insideMargin = PaddingValues(4.dp),
        colors = if (active) miFilledColors() else MiButtons.textButtonColors(),
        textStyle = MiuixTheme.textStyles.body2,
    )
}

@Composable
private fun MiStep(symbol: String, description: String, enabled: Boolean, click: () -> Unit) {
    val c = MiuixTheme.colorScheme
    MiIconButton(
        onClick = click,
        enabled = enabled,
        modifier = Modifier.size(38.dp).semantics { contentDescription = description },
    ) {
        MiText(
            symbol,
            fontSize = 21.sp,
            color = if (enabled) c.primary else c.disabledOnSecondaryVariant,
        )
    }
}

@Composable
private fun PerfAction(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    click: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    if (LocalMi.current) {
        MiButton(
            cornerRadius = MiCorners.compact,
            text = label,
            onClick = click,
            modifier = modifier,
            enabled = enabled,
            minHeight = 36.dp,
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors =
                MiButtons.textButtonColors(textColor = if (destructive) c.error else c.primary),
            textStyle = MiuixTheme.textStyles.body2,
        )
    } else if (destructive) {
        FilledTonalButton(
            onClick = click,
            modifier = modifier,
            enabled = enabled,
            colors =
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = c.errorContainer,
                    contentColor = c.onErrorContainer,
                ),
        ) {
            Text(label)
        }
    } else
        FilledTonalButton(onClick = click, modifier = modifier, enabled = enabled) { Text(label) }
}

@Composable
private fun Step(symbol: String, description: String, enabled: Boolean, action: () -> Unit) {
    FilledTonalIconButton(
        onClick = action,
        enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Text(symbol, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Options(options: List<Pair<String, String>>, value: String, select: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (id, name) ->
            val active = value == id
            if (LocalMi.current) {
                MiChoice(name, active, Modifier.weight(1f)) { if (!active) select(id) }
            } else
                Surface(
                    selected = active,
                    onClick = { if (!active) select(id) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(if (active) 24.dp else 14.dp),
                    color =
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        Text(name, style = MaterialTheme.typography.labelLarge)
                    }
                }
        }
    }
}

private fun degrees(raw: String) =
    BigDecimal(raw).movePointLeft(3).stripTrailingZeros().toPlainString()

private fun sliderDegrees(value: Long): String =
    if (value % 1000L == 0L) (value / 1000L).toString() else degrees(value.toString())

private fun readTtjTarget(doc: JSONObject): Int {
    val sections = doc.optJSONArray("sections") ?: return 95
    for (i in 0 until sections.length()) {
        val section = sections.optJSONObject(i) ?: continue
        if (!section.optString("title").contains("DYNAMIC-TTJ", ignoreCase = true)) continue
        val rows = section.optJSONArray("lines") ?: continue
        for (j in 0 until rows.length()) {
            val row = rows.optJSONObject(j) ?: continue
            if (row.optString("key").equals("target", ignoreCase = true)) {
                val value = row.optString("value").trim().toIntOrNull() ?: continue
                return (value / 1000).coerceIn(60, 105).let { ((it + 2) / 5) * 5 }
            }
        }
    }
    return 95
}

private fun readTiers(doc: JSONObject, d: Limit): List<Tier> {
    val tag =
        when (d.id) {
            "gpu" -> "MONITOR-GPU"
            "boost" -> "BOOST_LIMIT"
            else -> "SS-CPU" + d.id.drop(3)
        }
    val sections = doc.getJSONArray("sections")
    val rows =
        (0 until sections.length())
            .asSequence()
            .map { sections.getJSONObject(it) }
            .singleOrNull { it.optString("title").endsWith(tag) }
            ?.getJSONArray("lines") ?: return emptyList()
    fun values(k: String): List<String> {
        val row =
            (0 until rows.length())
                .asSequence()
                .map { rows.getJSONObject(it) }
                .singleOrNull { it.optString("key") == k } ?: return emptyList()
        val items =
            row.optJSONObject("multi")?.getJSONArray("items")
                ?: return listOf(row.optString("value").trim())
        return List(items.length()) { items.getJSONObject(it).getString("val").trim() }
    }
    val high = values("trig")
    val low = values("clr")
    val targets = values("target")
    if (
        high.size != targets.size ||
            low.size != targets.size ||
            (high + low + targets).any { it.toIntOrNull() == null }
    )
        return emptyList()
    return targets.indices.map { Tier(degrees(high[it]), degrees(low[it]), targets[it]) }
}

private fun Limit.display(v: String): String =
    labels[v]
        ?: when {
            v.isBlank() -> "选择"
            id.startsWith("cpu") ->
                "${v.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString()} MHz"
            id == "gpu" -> "索引 $v"
            else -> v
        }

private fun List<Tier>.same(other: List<Tier>) =
    size == other.size &&
        indices.all { i ->
            val a = this[i]
            val b = other[i]
            a.target == b.target &&
                (a.trig == b.trig || milli(a.trig) == milli(b.trig)) &&
                (a.clr == b.clr || milli(a.clr) == milli(b.clr))
        }

class PerformanceActions {
    var undo by mutableStateOf<(() -> Unit)?>(null)
    var preview by mutableStateOf<(() -> Unit)?>(null)
}

private data class Snapshot(
    val positions: Map<String, Int>,
    val tiers: List<List<Tier>>,
    val cores: Set<Int>,
    val lock: Tier,
)

private fun PerfDraft.snapshot(positions: Map<String, Int>) =
    Snapshot(
        positions.toMap(),
        devices.map { it.tiers.map(Tier::duplicate) },
        cores,
        lock.duplicate(),
    )

private fun PerfDraft.restore(s: Snapshot) {
    devices.forEachIndexed { i, d -> d.restore(s.tiers[i]) }
    cores = s.cores
    lock = s.lock.duplicate()
}

private fun snapStep(value: Float, step: Float, max: Float) =
    if (value >= max) max else ((value / step).roundToLong() * step).coerceAtMost(max)

@Composable
private fun Dial(
    label: String,
    display: String,
    pos: Float,
    max: Float,
    step: Float,
    accent: Boolean = false,
    onValue: (Float) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val tint = if (accent) c.tertiary else c.primary
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(
                display,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Step("−", "降低$label", pos > 0) { onValue((pos - step).coerceAtLeast(0f)) }
            ThermalSlider(label, display, pos, max, max > 0f, accent, Modifier.weight(1f)) {
                onValue(snapStep(it, step, max))
            }
            Step("+", "提高$label", pos < max) { onValue((pos + step).coerceAtMost(max)) }
        }
    }
}

@Composable
private fun LockTemperature(temp: Tier) {
    val high = remember(temp.trig) { milli(temp.trig) ?: 0 }
    val low = remember(temp.clr) { milli(temp.clr) ?: 0 }
    val ceiling = remember(temp) { maxOf(70000, high, low).toFloat() }
    fun snap(v: Float) = sliderDegrees(v.toLong().coerceIn(0L, ceiling.toLong()))
    if (LocalMi.current) {
        InlineTrack("停用", "${temp.trig} ℃", high.toFloat(), ceiling, 1000f, true, true, true, {}) {
            temp.trig = snap(it)
        }
        InlineTrack("恢复", "${temp.clr} ℃", low.toFloat(), ceiling, 1000f, true, true, false, {}) {
            temp.clr = snap(it)
        }
    } else {
        Dial("停用温度", "${temp.trig} ℃", high.toFloat(), ceiling, 1000f, true) {
            temp.trig = snap(it)
        }
        Dial("恢复温度", "${temp.clr} ℃", low.toFloat(), ceiling, 1000f) { temp.clr = snap(it) }
    }
    if (low >= high)
        Text(
            "解除温度必须低于触发温度",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThermalSlider(
    label: String,
    display: String,
    value: Float,
    limit: Float,
    enabled: Boolean,
    accent: Boolean,
    modifier: Modifier,
    finish: () -> Unit = {},
    move: (Float) -> Unit,
) {
    val sliderModifier =
        modifier.semantics {
            contentDescription = label
            stateDescription = display
        }
    val position = value.coerceIn(0f, limit)
    val range = remember(limit) { 0f..limit.coerceAtLeast(1f) }
    if (LocalMi.current) {
        top.yukonga.miuix.kmp.basic.Slider(
            value = position,
            onValueChange = move,
            onValueChangeFinished = finish,
            modifier = sliderModifier,
            enabled = enabled,
            valueRange = range,
            height = 20.dp,
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    val tint =
        when {
            !enabled -> colors.outline
            accent -> colors.tertiary
            else -> colors.primary
        }
    val source = remember { MutableInteractionSource() }
    val moving by source.collectIsDraggedAsState()
    val thumbScale by
        androidx.compose.animation.core.animateFloatAsState(
            if (moving) 1.2f else 1f,
            androidx.compose.animation.core.spring(dampingRatio = .78f, stiffness = 700f),
            label = "thumb",
        )
    val slider = remember(limit) { SliderState(position, 0, range) }
    slider.value = position
    Slider(
        state = slider,
        onValueChange = move,
        onValueChangeFinished = finish,
        enabled = enabled,
        interactionSource = source,
        modifier = sliderModifier,
        thumb = {
            Box(
                Modifier.size(20.dp)
                    .graphicsLayer {
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .background(tint, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(if (moving) 9.dp else 6.dp)
                        .background(colors.surface, CircleShape)
                )
            }
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val rtl = layoutDirection == LayoutDirection.Rtl
                val start = Offset(if (rtl) size.width else 0f, size.height / 2)
                val end = Offset(if (rtl) 0f else size.width, size.height / 2)
                val f = (state.value / range.endInclusive).coerceIn(0f, 1f)
                drawLine(colors.outlineVariant, start, end, size.height, StrokeCap.Round)
                drawLine(tint, start, start + (end - start) * f, size.height, StrokeCap.Round)
            }
        },
    )
}

@Composable
private fun InlineTrack(
    label: String,
    text: String,
    value: Float,
    max: Float,
    step: Float,
    changed: Boolean,
    enabled: Boolean,
    accent: Boolean,
    checkpoint: () -> Unit,
    update: (Float) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val tint = if (accent) c.tertiary else c.primary
    var dragValue by remember { mutableFloatStateOf(Float.NaN) }
    val active = enabled && max > 0f
    fun apply(v: Float, drag: Boolean) {
        val next = v.coerceIn(0f, max)
        val previous = dragValue
        if (next == (if (previous.isNaN()) value else previous)) return
        if (!drag || previous.isNaN()) checkpoint()
        dragValue = if (drag) next else Float.NaN
        update(next)
    }
    if (LocalMi.current) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MiText(label, style = MiuixTheme.textStyles.body2, color = c.onSurfaceVariant)
            MiStep("−", "降低$label", active && value > 0f) { apply(value - step, false) }
            ThermalSlider(
                label,
                text,
                value,
                max,
                active,
                accent,
                Modifier.weight(1f),
                { dragValue = Float.NaN },
            ) {
                apply(snapStep(it, step, max), true)
            }
            MiStep("+", "提高$label", active && value < max) { apply(value + step, false) }
            MiText(
                text,
                Modifier.width(78.dp),
                textAlign = TextAlign.End,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = if (changed) c.primary else c.onSurface,
            )
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            Modifier.width(36.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            color = c.onSurfaceVariant,
        )
        IconButton(
            enabled = active && value > 0f,
            modifier = Modifier.size(40.dp).semantics { contentDescription = "降低$label" },
            onClick = { apply(value - step, false) },
        ) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        ThermalSlider(
            label,
            text,
            value,
            max,
            active,
            accent,
            Modifier.weight(1f).padding(horizontal = 3.dp),
            { dragValue = Float.NaN },
        ) {
            apply(snapStep(it, step, max), true)
        }
        IconButton(
            enabled = active && value < max,
            modifier = Modifier.size(40.dp).semantics { contentDescription = "提高$label" },
            onClick = { apply(value + step, false) },
        ) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            text,
            Modifier.width(86.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (changed) tint else c.onSurface,
        )
    }
}

@Composable
private fun MiTierSelector(d: Limit, index: Int, invalid: Boolean, select: (Int) -> Unit) {
    val tier = d.tiers.getOrNull(index) ?: return
    var open by remember(tier) { mutableStateOf(false) }
    val count = d.tiers.size
    val c = MaterialTheme.colorScheme
    MiStep("‹", "上一档", index > 0) { select((index - 1).coerceAtLeast(0)) }
    Box(contentAlignment = Alignment.Center) {
        MiButton(
            cornerRadius = MiCorners.compact,
            text = "${index + 1} / $count 档 ▾",
            onClick = { open = true },
            minHeight = 32.dp,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            colors = MiButtons.textButtonColors(textColor = if (invalid) c.error else c.onSurface),
            textStyle = MiuixTheme.textStyles.body2,
        )
        WindowListPopup(
            show = open,
            alignment = PopupPositionProvider.Align.End,
            maxHeight = 340.dp,
            onDismissRequest = { open = false },
        ) {
            ListPopupColumn {
                d.tiers.forEachIndexed { n, level ->
                    DropdownImpl(
                        item =
                            DropdownItem(
                                text = "第 ${n + 1} 档 · ${d.display(level.target)}",
                                summary = "触发 ${level.trig} ℃   解除 ${level.clr} ℃",
                            ),
                        optionSize = count,
                        isSelected = index == n,
                        index = n,
                    ) {
                        open = false
                        select(n)
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencyTrack(d: Limit, t: Tier, original: Tier?, checkpoint: () -> Unit) {
    val opts = d.sortedChoices
    val indices = d.choiceIndices
    val target = t.target
    val idx = indices[target] ?: -1
    val fallback = t.originalTarget
    val offset = if ((fallback.isNotEmpty() || d.tiers.size == 1) && fallback !in indices) 1 else 0
    InlineTrack(
        "频率",
        if (target.isEmpty()) "未设置" else d.display(target),
        (idx + offset).coerceAtLeast(0).toFloat(),
        (opts.lastIndex + offset).coerceAtLeast(0).toFloat(),
        1f,
        original?.target != target,
        opts.isNotEmpty(),
        false,
        checkpoint,
    ) { v ->
        t.target = opts.getOrNull(v.toInt() - offset)?.first ?: fallback
        if (t.target.isBlank()) {
            t.trig = "15"
            t.clr = "10"
        }
    }
}

@Composable
private fun TemperatureTrack(
    t: Tier,
    original: Tier?,
    position: State<Int>,
    ceiling: Float,
    trigger: Boolean,
    checkpoint: () -> Unit,
) {
    val raw = if (trigger) t.trig else t.clr
    val baseline = if (trigger) original?.trig else original?.clr
    InlineTrack(
        if (trigger) "触发" else "解除",
        "$raw ℃",
        position.value.toFloat(),
        ceiling,
        1000f,
        baseline != raw,
        true,
        trigger,
        checkpoint,
    ) {
        val next = sliderDegrees(it.toLong())
        if (trigger) t.trig = next else t.clr = next
    }
}

@Composable
private fun InlineTier(
    d: Limit,
    i: Int,
    originals: List<Tier>,
    modified: Boolean,
    checkpoint: () -> Unit,
    select: (Int) -> Unit,
) {
    val t = d.tiers.getOrNull(i) ?: return
    val original = originals.getOrNull(i)
    val colors = MaterialTheme.colorScheme
    val high = remember(t) { derivedStateOf { milli(t.trig) ?: 0 } }
    val low = remember(t) { derivedStateOf { milli(t.clr) ?: 0 } }
    val invalid by remember(t) { derivedStateOf { low.value >= high.value } }
    val enabled by remember(t) { derivedStateOf { t.target.isNotEmpty() } }
    val ceiling =
        remember(t) {
            maxOf(
                    70000,
                    original?.let { milli(it.trig) } ?: 0,
                    original?.let { milli(it.clr) } ?: 0,
                    high.value,
                    low.value,
                )
                .toFloat()
        }
    val mi = LocalMi.current
    AdaptiveCard {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = if (mi) 16.dp else 12.dp, vertical = if (mi) 12.dp else 9.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (mi) {
                    Column(Modifier.weight(1f)) {
                        MiText(
                            d.name,
                            fontWeight = FontWeight.Medium,
                            color = if (modified) colors.primary else colors.onSurface,
                        )
                        if (d.cores.isNotEmpty())
                            MiText(
                                if (d.cores.size == 1) "CPU ${d.cores.first()}"
                                else "CPU ${d.cores.first()}–${d.cores.last()}",
                                style = MiuixTheme.textStyles.footnote1,
                                color = colors.onSurfaceVariant,
                            )
                    }
                } else {
                    Text(
                        d.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (modified) colors.primary else colors.onSurface,
                    )
                    if (d.cores.isNotEmpty())
                        Text(
                            "  CPU " +
                                if (d.cores.size == 1) "${d.cores.first()}"
                                else "${d.cores.first()}–${d.cores.last()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    Spacer(Modifier.weight(1f))
                }
                val count = d.tiers.size
                val last = i == count - 1
                var show by remember(t) { mutableStateOf(false) }
                if (mi && count > 1) MiTierSelector(d, i, invalid, select)
                else if (count > 1) {
                    IconButton(
                        enabled = i > 0,
                        onClick = { select((i - 1).coerceAtLeast(0)) },
                        modifier = Modifier.semantics { contentDescription = "上一档" },
                    ) {
                        Text("−", style = MaterialTheme.typography.titleLarge)
                    }
                    Box(contentAlignment = Alignment.Center) {
                        Surface(
                            onClick = { show = true },
                            color =
                                if (invalid) colors.errorContainer else colors.secondaryContainer,
                            shape = CircleShape,
                        ) {
                            Box(
                                Modifier.heightIn(min = 36.dp).padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${i+1} / $count 档 ▾",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = show,
                            onDismissRequest = { show = false },
                            modifier = Modifier.heightIn(max = 340.dp),
                        ) {
                            d.tiers.forEachIndexed { n, level ->
                                DropdownMenuItem(
                                    onClick = {
                                        show = false
                                        select(n)
                                    },
                                    text = {
                                        Column(verticalArrangement = Arrangement.Center) {
                                            Text(
                                                "第 ${n+1} 档  ·  ${d.display(level.target)}",
                                                fontWeight = FontWeight.SemiBold,
                                                color =
                                                    if (i == n) colors.primary else colors.onSurface,
                                            )
                                            Text(
                                                "触发 ${level.trig} ℃   解除 ${level.clr} ℃",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    trailingIcon = { if (i == n) Text("✓", color = colors.primary) },
                                )
                            }
                        }
                    }
                }
                val advance: () -> Unit = {
                    if (d.tiers.getOrNull(i) === t && d.tiers.size == count) {
                        if (last) {
                            checkpoint()
                            d.tiers.add(t.duplicate())
                        }
                        select(i + 1)
                    }
                }
                if (mi)
                    MiStep(
                        if (last) "+" else "›",
                        if (last) "复制当前档并新增" else "下一档",
                        !last || enabled,
                        advance,
                    )
                else
                    FilledTonalIconButton(
                        enabled = !last || enabled,
                        onClick = advance,
                        modifier =
                            Modifier.semantics {
                                contentDescription = if (last) "复制当前档并新增" else "下一档"
                            },
                    ) {
                        Text("+", style = MaterialTheme.typography.titleLarge)
                    }
            }
            if (mi) Spacer(Modifier.height(4.dp))
            key(t) {
                if (d.id == "boost") {
                    Options(d.choices, t.target) {
                        if (it != t.target) {
                            checkpoint()
                            t.target = it
                        }
                    }
                    if (mi) Spacer(Modifier.height(16.dp))
                } else FrequencyTrack(d, t, original, checkpoint)
                if (enabled) {
                    TemperatureTrack(t, original, high, ceiling, true, checkpoint)
                    TemperatureTrack(t, original, low, ceiling, false, checkpoint)
                    if (invalid)
                        Text(
                            "解除温度应低于触发温度",
                            color = colors.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                }
            }
            if (modified || d.tiers.size > 1)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PerfAction("还原", Modifier.weight(1f), enabled = modified) {
                        checkpoint()
                        d.restore(originals)
                        select(0)
                    }
                    if (d.tiers.size > 1)
                        PerfAction("删除", modifier = Modifier.weight(1f), destructive = true) {
                            if (d.tiers.size > 1 && d.tiers.getOrNull(i) === t) {
                                checkpoint()
                                d.tiers.removeAt(i)
                                select(i.coerceAtMost(d.tiers.lastIndex))
                            }
                        }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoresSheet(draft: PerfDraft, close: () -> Unit, save: (Set<Int>, Tier) -> Unit) {
    val groups = remember(draft) { draft.devices.filter { it.cores.isNotEmpty() } }
    val total = remember(groups) { groups.flatMap { it.cores }.distinct().size }
    var picked by remember { mutableStateOf(draft.cores) }
    val t = remember { draft.lock.duplicate() }
    val c = MaterialTheme.colorScheme
    val valid =
        picked.isEmpty() ||
            (picked.size < total && (milli(t.clr) ?: Int.MAX_VALUE) < (milli(t.trig) ?: 0))
    if (LocalMi.current) {
        AppSheet(onDismissRequest = close) { finish ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MiSheetHeader("高温停用核心") { finish(close) }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MiSection {
                        Column(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 12.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiText(
                                    if (total == 0) "未读取到核心"
                                    else if (picked.isEmpty()) "选择要停用的核心"
                                    else "停用 ${picked.size} 核 · 保留 ${total-picked.size} 核",
                                    Modifier.weight(1f),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = c.onSurface,
                                )
                                MiText(
                                    "清空",
                                    Modifier.clickable(enabled = picked.isNotEmpty()) {
                                            picked = emptySet()
                                        }
                                        .padding(8.dp),
                                    fontSize = 15.sp,
                                    color =
                                        if (picked.isEmpty()) c.onSurfaceVariant.copy(alpha = .5f)
                                        else c.primary,
                                )
                            }
                            groups.forEach { group ->
                                group.cores.chunked(4).forEachIndexed { index, row ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MiText(
                                            if (index == 0) group.name else "",
                                            Modifier.width(52.dp),
                                            fontSize = 14.sp,
                                            color = c.onSurfaceVariant,
                                        )
                                        repeat(4) { i ->
                                            val n = row.getOrNull(i)
                                            if (n == null) Spacer(Modifier.weight(1f))
                                            else {
                                                val chosen = n in picked
                                                MiChoice(
                                                    "$n",
                                                    chosen,
                                                    Modifier.weight(1f).semantics {
                                                        contentDescription = "CPU $n"
                                                    },
                                                    chosen || picked.size < total - 1,
                                                ) {
                                                    if (n in picked) picked = picked - n
                                                    else if (picked.size < total - 1)
                                                        picked = picked + n
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (picked.isEmpty())
                        MiText(
                            "高温时停用所选核心，降温后自动恢复。至少保留一核。",
                            Modifier.padding(horizontal = 12.dp),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = c.onSurfaceVariant,
                        )
                    else
                        MiSection {
                            Column(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MiText(
                                    "温度设置",
                                    Modifier.padding(start = 3.dp),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = c.onSurface,
                                )
                                LockTemperature(t)
                            }
                        }
                }
                ActionButton("保存", valid, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    finish { save(picked, t) }
                }
            }
        }
        return
    }
    AppSheet(onDismissRequest = close) { finish ->
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "高温停用核心",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = { finish(close) }) { Text("取消") }
            }
            Text(
                if (total == 0) "未读取到核心" else "点选要停用的核心，降温后自动恢复。至少保留一核。",
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
            )
            groups.forEach { group ->
                group.cores.chunked(4).forEachIndexed { index, row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            if (index == 0) group.name else "",
                            Modifier.width(50.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        repeat(4) { i ->
                            val n = row.getOrNull(i)
                            if (n == null) Spacer(Modifier.weight(1f))
                            else {
                                val chosen = n in picked
                                Surface(
                                    selected = chosen,
                                    onClick = { picked = if (chosen) picked - n else picked + n },
                                    enabled = chosen || picked.size < total - 1,
                                    shape = RoundedCornerShape(if (chosen) 24.dp else 13.dp),
                                    modifier =
                                        Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                            contentDescription = "CPU $n"
                                        },
                                    color = if (chosen) c.primary else c.surfaceContainerHighest,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            if (chosen) "✓ $n" else "$n",
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (picked.isEmpty()) "未选择 · 保持原配置"
                    else "停用 ${picked.size} 核  /  保留 ${total-picked.size} 核",
                    Modifier.weight(1f),
                    color = c.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = { picked = emptySet() }, enabled = picked.isNotEmpty()) {
                    Text("清空选择")
                }
            }
            Reveal(picked.isNotEmpty()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LockTemperature(t)
                }
            }
            ActionButton(
                title = "保存",
                enabled = valid,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            ) {
                finish { save(picked, t) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeSheet(
    api: Api,
    dest: Destination,
    close: () -> Unit,
    apply: (Destination) -> Unit,
) {
    var scene by remember { mutableStateOf(dest.scene) }
    var where by remember { mutableStateOf(dest.where) }
    val file = dest.file.takeIf { where == dest.where && scene == dest.scene }
    val request = remember(scene, where) { Destination(scene, where) }
    var names by remember(request) { mutableStateOf<List<String>?>(null) }
    var error by remember(request) { mutableStateOf("") }
    LaunchedEffect(request) {
        try {
            val list = fileList(api, request).names
            if (request.scene != scene || request.where != where) return@LaunchedEffect
            names = list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message?.takeIf { it.isNotBlank() } ?: "读取文件列表失败"
        }
    }
    ConfigFilePicker(
        scopes,
        scenes,
        where,
        scene,
        file,
        names,
        error,
        { where = it },
        { scene = it },
        close,
        performance = true,
    ) { name ->
        val list = names
        if (
            request.scene == scene &&
                request.where == where &&
                !list.isNullOrEmpty() &&
                (name.isEmpty() || name in list)
        )
            apply(request.copy(file = name))
    }
}

private fun supportsFrequency(mode: String) = mode == "cool" || mode == "pro"

@Composable
fun Performance(
    mode: String,
    api: Api,
    actions: PerformanceActions,
    openHome: () -> Unit,
    onDirty: (Boolean) -> Unit,
) {
    key(mode, api) {
        if (!supportsFrequency(mode) && mode != "extreme" && mode != "danger") {
            LaunchedEffect(Unit) { onDirty(false) }
            PerformanceNotice(mode, openHome)
        } else {
            var draft by remember { mutableStateOf<PerfDraft?>(null) }
            var retry by remember { mutableIntStateOf(0) }
            var ttjAvailable by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(retry) {
                error = null
                try {
                    val hw = api.call("hardware") as JSONObject
                    ttjAvailable = hw.optBoolean("ttjAvailable", false)
                    draft = withContext(Dispatchers.Default) { PerfDraft(limits(hw)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = "读取硬件失败：${e.message}"
                }
            }
            val state = draft
            if (state == null) {
                LaunchedEffect(Unit) { onDirty(false) }
                Box(Modifier.padding(16.dp)) {
                    if (error == null) PerfLoading(Modifier.fillMaxWidth())
                    else
                        Block {
                            val mi = LocalMi.current
                            Column(
                                Modifier.fillMaxWidth().padding(if (mi) 20.dp else 0.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(error.orEmpty(), color = MaterialTheme.colorScheme.onSurface)
                                if (mi) PerfAction("重试") { retry++ }
                                else TextButton(onClick = { retry++ }) { Text("重试") }
                            }
                        }
                }
            } else if (!supportsFrequency(mode) && !ttjAvailable) {
                LaunchedEffect(Unit) { onDirty(false) }
                PerformanceNotice(mode, openHome)
            } else PerformanceForm(mode, api, state, actions, onDirty, ttjAvailable)
        }
    }
}

private class Pending(
    val title: String,
    val detail: String,
    val confirm: String,
    val action: () -> Unit,
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PerformanceForm(
    mode: String,
    api: Api,
    draft: PerfDraft,
    actions: PerformanceActions,
    onDirty: (Boolean) -> Unit,
    ttjAvailable: Boolean,
) {
    var dest by remember { mutableStateOf(Destination(file = "thermal-normal.conf")) }
    var refresh by remember { mutableIntStateOf(0) }
    var ttj by remember(dest, refresh) { mutableIntStateOf(95) }
    var baseTtj by remember(dest, refresh) { mutableIntStateOf(95) }
    var ttjTouched by remember(dest, refresh) { mutableStateOf(false) }
    val hasTtjEdit = ttjAvailable && ttjTouched
    var files by remember(dest, refresh) { mutableStateOf<FileList?>(null) }
    var loadError by remember(dest, refresh) { mutableStateOf<String?>(null) }

    var pending by remember { mutableStateOf<Pending?>(null) }
    var preview by remember { mutableStateOf<WritePreview?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    var range by remember { mutableStateOf(false) }
    val positions = remember(dest, refresh) { mutableStateMapOf<String, Int>() }
    var lockOpen by remember { mutableStateOf(false) }
    var base by remember(dest, refresh) { mutableStateOf<List<List<Tier>>?>(null) }
    val history = remember(dest, refresh) { mutableStateListOf<Snapshot>() }
    fun checkpoint() {
        if (history.size >= 60) history.removeAt(0)
        history.add(draft.snapshot(positions))
    }
    val initial = base
    val modified =
        remember(initial, draft) {
            draft.devices.mapIndexed { i, d ->
                val originals = initial?.get(i)
                derivedStateOf(structuralEqualityPolicy()) {
                    when {
                        originals == null -> false
                        originals.isEmpty() -> d.tiers.any { it.target.isNotEmpty() }
                        else -> !d.tiers.same(originals)
                    }
                }
            }
        }
    val dirty by
        remember(initial, draft, ttj, baseTtj, ttjAvailable, ttjTouched) {
            derivedStateOf {
                initial != null && (modified.any { it.value } || draft.cores.isNotEmpty() || hasTtjEdit)
            }
        }
    val targets = files
    val names = targets?.names.orEmpty()
    LaunchedEffect(dirty) { onDirty(dirty) }
    val loading = dest
    LaunchedEffect(loading, refresh) {
        draft.resetLock()
        try {
            val (inventory, config) = inventory(api, loading, load = true)
            files = inventory
            val list = inventory.names
            if (list.isEmpty()) error("没有匹配文件，请切换范围")
            if (loading.file.isNotBlank() && loading.file !in list) error("文件不存在，请重新选择")
            val doc =
                if (loading.file.isBlank()) null
                else {
                    val r = checkNotNull(config) { "未读取到配置文件" }
                    if (r.optBoolean("placeholder")) error("当前为空配置，请选择其他文件")
                    r.getJSONObject("doc")
                }
            val loaded =
                withContext(Dispatchers.Default) {
                    draft.devices.map { d -> if (doc == null) emptyList() else readTiers(doc, d) }
                }
            loaded.forEachIndexed { i, tiers -> draft.devices[i].restore(tiers) }
            val existingTtj = doc?.let(::readTtjTarget) ?: 95
            baseTtj = existingTtj
            ttj = existingTtj
            ttjTouched = false
            base = loaded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.message ?: "读取失败"
        }
    }
    fun switch(next: Destination) {
        range = false
        if (next == dest && loadError == null) return
        fun reload() {
            dest = next
            refresh++
        }
        if (!dirty) reload() else pending = Pending("放弃未保存的修改？", "切换后会重新读取配置。", "放弃并切换", ::reload)
    }
    if (range) RangeSheet(api, dest, { range = false }, ::switch)
    val previewNow by
        rememberUpdatedState<() -> Unit> {
            if (!saving && targets != null && dirty && loadError == null) {
                focus.clearFocus()
                try {
                    val touched = draft.devices.filterIndexed { i, _ -> modified[i].value }
                    preview = draft.preview(dest, targets, touched, ttj.takeIf { hasTtjEdit })
                } catch (e: Exception) {
                    message = e.message ?: "请检查配置"
                }
            }
        }
    val canUndo = history.isNotEmpty() && !saving && loadError == null
    val canPreview = dirty && !saving && loadError == null
    DisposableEffect(actions, canUndo, canPreview, dest, refresh) {
        if (canUndo)
            actions.undo = {
                if (history.isNotEmpty()) {
                    val old = history.removeAt(history.lastIndex)
                    draft.restore(old)
                    positions.clear()
                    positions.putAll(old.positions)
                }
            }
        if (canPreview) actions.preview = { previewNow() }
        onDispose {
            actions.undo = null
            actions.preview = null
        }
    }
    if (lockOpen)
        CoresSheet(draft, { lockOpen = false }) { cores, temp ->
            if (
                cores != draft.cores ||
                    (cores.isNotEmpty() &&
                        (draft.lock.trig != temp.trig || draft.lock.clr != temp.clr))
            ) {
                checkpoint()
                draft.cores = cores
                draft.lock = if (cores.isEmpty()) Tier() else temp
            }
            lockOpen = false
        }
    val miLayout = LocalMi.current
    key(dest, refresh) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = if (miLayout) 12.dp else 16.dp),
            contentPadding =
                PaddingValues(
                    top = if (miLayout) 6.dp else 0.dp,
                    bottom = 18.dp + LocalDockSpace.current,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "config-selector", contentType = "config-selector") {
                ConfigCard(
                    "${dest.sceneName}  /  ${dest.scopeName}" +
                        if (dest.where != "both" || dest.file.isEmpty() || targets == null) ""
                        else if (dest.file in targets.system) " · 显示系统值" else " · 显示模板值",
                    dest.file.ifEmpty { "批量 · ${names.size} 个文件" },
                ) {
                    range = true
                }
            }
            if (ttjAvailable) {
                item(key = "dynamic-ttj", contentType = "dynamic-ttj") {
                    val changeTtj: (Float) -> Unit = { raw ->
                        val next = (raw / 5f).roundToInt() * 5
                        if (next != ttj || !ttjTouched) {
                            ttj = next
                            ttjTouched = true
                        }
                    }
                    if (LocalMi.current) {
                        MiSection {
                            ArrowPreference(
                            title = "TTJ 调节",
                            summary = "修改 CPU 目标温度墙",
                            insideMargin = PaddingValues(20.dp, 14.dp),
                            startAction = {
                                top.yukonga.miuix.kmp.basic.Icon(
                                    MiuixIcons.Symbol.Tune.toImageVector(weight = 620f),
                                    null,
                                    Modifier.size(24.dp),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            },
                            endActions = {
                                MiText(
                                    "$ttj °C",
                                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            },
                            onClick = {},
                            bottomAction = {
                                MiSlider(
                                    value = ttj.toFloat(),
                                    onValueChange = changeTtj,
                                    onValueChangeFinished = {},
                                    valueRange = 60f..105f,
                                    modifier = Modifier.fillMaxWidth(),
                                    steps = 8,
                                    showKeyPoints = true,
                                    hapticEffect = MiSliderDefaults.SliderHapticEffect.Step,
                                )
                            },
                        )
                        }
                    } else {
                        Surface(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(MiCorners.hero),
                            color = colors.surfaceContainerHigh,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    top.yukonga.miuix.kmp.basic.Icon(
                                        MiuixIcons.Symbol.Tune.toImageVector(weight = 620f),
                                        null,
                                        Modifier.size(23.dp),
                                        tint = colors.primary,
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text("TTJ 调节", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("修改 CPU 目标温度墙", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                    Text("$ttj °C", style = MaterialTheme.typography.titleMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Slider(
                                    value = ttj.toFloat(),
                                    onValueChange = changeTtj,
                                    valueRange = 60f..105f,
                                    steps = 8,
                                    enabled = !saving,
                                    modifier = Modifier.height(28.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (loadError != null) {
                item(key = "error") {
                    Column {
                        Text(loadError.orEmpty(), Modifier.padding(12.dp))
                        if (LocalMi.current) PerfAction("重试") { switch(dest) }
                        else TextButton(onClick = { switch(dest) }) { Text("重试") }
                    }
                }
            } else if (initial == null) {
                item(key = "loading") { PerfLoading(Modifier.fillMaxWidth()) }
            } else if (supportsFrequency(mode)) {
                draft.devices.forEachIndexed { di, d ->
                    item(key = d.id, contentType = if (d.id == "boost") "boost" else "frequency") {
                        if (dest.file.isNotEmpty() && initial[di].isEmpty())
                            Text(
                                "${d.name} · 此文件无可编辑档位",
                                Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        else if (d.tiers.isNotEmpty()) {
                            val i = (positions[d.id] ?: 0).coerceIn(0, d.tiers.lastIndex)
                            InlineTier(d, i, initial[di], modified[di].value, ::checkpoint) {
                                positions[d.id] = it
                            }
                        }
                    }
                }
                item {
                    val selected = draft.cores.isNotEmpty()
                    val summary =
                        if (selected)
                            "${draft.lock.trig} ℃ 停用 ${draft.cores.size} 核 · ${draft.lock.clr} ℃ 恢复"
                        else "选择高温时停用的 CPU 核心"
                    if (LocalMi.current) {
                        AdaptiveCard {
                            MiRow(
                                title = "锁核",
                                summary = summary,
                                startAction = { ToolIcon(ToolGlyph.Lock) },
                                endActions = { MiNext() },
                                insideMargin = PaddingValues(18.dp, 16.dp),
                                onClick = { lockOpen = true },
                            )
                        }
                        return@item
                    }
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        onClick = { lockOpen = true },
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected) colors.tertiaryContainer else colors.surfaceContainer,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                val ids = draft.devices.flatMap { it.cores }.distinct().take(8)
                                ids.chunked(4).forEach { group ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        group.forEach { n ->
                                            Surface(
                                                Modifier.size(10.dp),
                                                shape = RoundedCornerShape(3.dp),
                                                color =
                                                    if (n in draft.cores) colors.tertiary
                                                    else colors.outlineVariant,
                                            ) {}
                                        }
                                    }
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "锁核",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(summary, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                if (selected) "修改  ›" else "设置  ›",
                                color = colors.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
    pending?.let { p ->
        AppDialog(
            onDismissRequest = { pending = null },
            title = { Text(p.title) },
            text = { Text(p.detail) },
            dismissButton = { DialogCancel(onClick = { pending = null }) { Text("取消") } },
            confirmButton = {
                DialogConfirm(
                    onClick = {
                        pending = null
                        focus.clearFocus()
                        p.action()
                    }
                ) {
                    Text(p.confirm)
                }
            },
        )
    }
    preview?.let { summary ->
        val args = summary.args
        AppDialog(
            onDismissRequest = { preview = null },
            title = { Text("确认写入性能配置") },
            text = { WriteSummary(dest, summary) },
            dismissButton = { DialogCancel(onClick = { preview = null }) { Text("继续修改") } },
            confirmButton = {
                DialogConfirm(
                    onClick = {
                        if (saving || preview == null) return@DialogConfirm
                        preview = null
                        saving = true
                        val target = dest
                        scope.launch {
                            try {
                                val latest = fileList(api, target)
                                check(mode == api.mode && target == dest) { "模式或写入范围已变化，请重新检查" }
                                val selected = latest.selected(target.file)
                                if (selected != targets?.selected(target.file)) {
                                    if (target.file.isEmpty() && latest.names.isNotEmpty())
                                        files = latest
                                    else loadError = "目标文件已变化，请重新选择范围。重新读取将放弃草稿。"
                                    error("目标文件列表已变化，请重新检查写入范围")
                                }
                                val result = api.call("frequency", args) as JSONObject
                                val sys = result.optInt("sys", 0)
                                val mod = result.optInt("mod", 0)
                                val hit = result.optInt("hit", 0)
                                val total = selected.system.size + selected.module.size
                                val saved =
                                    if (target.where == "both") "系统 $sys 个文件，模板 $mod 个文件"
                                    else if (target.where == "sys") "系统 $sys 个文件" else "模板 $mod 个文件"
                                val partial = draft.cores.isEmpty() && hit < total
                                if (sys + mod > 0 || hit >= total) refresh++
                                message =
                                    when {
                                        sys + mod > 0 ->
                                            "已保存：$saved" +
                                                if (partial) "。共 $total 个目标，匹配 $hit 个。" else ""
                                        hit > 0 ->
                                            "已匹配 $hit / $total 个文件，未产生修改。" +
                                                if (hit < total) "草稿已保留。" else ""
                                        else -> "未找到对应的限制段，没有修改文件。草稿已保留。"
                                    }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message =
                                    e.message?.takeIf { it.startsWith("配置已写入") }
                                        ?: "保存未确认：${e.message}"
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) {
                    Text("写入配置")
                }
            },
        )
    }
    if (saving)
        AppDialog(
            onDismissRequest = null,
            title = { Text("正在保存") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
            confirmButton = {},
        )
    message?.let { text ->
        AppDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = { DialogCancel(onClick = { message = null }) { Text("知道了") } },
        )
    }
}
