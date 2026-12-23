package com.eclipse.thermal

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ConfigFilePicker(
    sources: List<Pair<String, String>>,
    scenes: List<Pair<String, String>>,
    source: String,
    scene: String,
    selected: String?,
    names: List<String>?,
    error: String,
    changeSource: (String) -> Unit,
    changeScene: (String) -> Unit,
    close: () -> Unit,
    performance: Boolean = false,
    pick: (String) -> Unit,
) {
    val c = MiuixTheme.colorScheme
    val query = rememberTextFieldState()
    val focus = LocalFocusManager.current
    val filter = query.text.toString().trim()
    val results =
        remember(names, filter) {
            if (filter.isEmpty()) names.orEmpty()
            else names.orEmpty().filter { it.contains(filter, true) }
        }
    if (!LocalMi.current) {
        MaterialPicker(
            sources,
            scenes,
            source,
            scene,
            selected,
            names,
            error,
            changeSource,
            changeScene,
            close,
            performance,
            query,
            results,
            pick,
        )
        return
    }
    val searchIcon = remember { MiuixIcons.Symbol.Search.toImageVector(weight = 500f) }
    val fileIcon = remember { MiuixIcons.Symbol.Document.toImageVector(weight = 480f) }
    val check = remember { MiuixIcons.Symbol.Ok.toImageVector(weight = 620f) }
    AppSheet(onDismissRequest = close) { finish ->
        Column(
            Modifier.fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MiSheetHeader(if (performance) "编辑范围" else "选择配置文件") { finish(close) }
            TextField(
                state = query,
                modifier = Modifier.fillMaxWidth(),
                label = "搜索文件名",
                lineLimits = TextFieldLineLimits.SingleLine,
                useLabelAsPlaceholder = true,
                cornerRadius = 24.dp,
                insideMargin = DpSize(16.dp, 10.dp),
                leadingIcon = {
                    Icon(
                        searchIcon,
                        null,
                        Modifier.padding(start = 16.dp, end = 10.dp).size(19.dp),
                        tint = c.onSurfaceVariantSummary,
                    )
                },
            )
            key(filter) {
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 430.dp)
                ) {
                    item(key = "filters") {
                        MiSection {
                            if (sources.size > 1)
                                WindowDropdownPreference(
                                    title = if (performance) "写入位置" else "来源",
                                    items = sources.map { it.second },
                                    selectedIndex = sources.indexOfFirst { it.first == source },
                                    startAction = { ToolIcon(ToolGlyph.Source) },
                                    insideMargin = PaddingValues(18.dp, 13.dp),
                                    onExpandedChange = { if (it) focus.clearFocus() },
                                    onSelectedIndexChange = { changeSource(sources[it].first) },
                                )
                            WindowDropdownPreference(
                                title = "场景",
                                items = scenes.map { it.second },
                                selectedIndex = scenes.indexOfFirst { it.first == scene },
                                startAction = { ToolIcon(ToolGlyph.Templates) },
                                insideMargin = PaddingValues(18.dp, 13.dp),
                                onExpandedChange = { if (it) focus.clearFocus() },
                                onSelectedIndexChange = { changeScene(scenes[it].first) },
                            )
                        }
                    }
                    item(key = "count") {
                        MiText(
                            when {
                                error.isNotBlank() -> error
                                names == null -> "正在读取配置…"
                                results.isEmpty() -> if (filter.isEmpty()) "该场景暂无配置" else "没有匹配的文件"
                                else -> "配置文件 · ${results.size}"
                            },
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            color = if (error.isBlank()) c.onSurfaceVariantSummary else c.error,
                            fontSize = 13.sp,
                        )
                    }
                    if (performance && !names.isNullOrEmpty() && filter.isEmpty())
                        item(key = "batch") {
                            Column(Modifier.padding(bottom = 10.dp)) {
                                MiSection {
                                    BasicComponent(
                                        title = "批量调节 · 全部 ${names.size} 个文件",
                                        summary = "仅修改填写的参数，不载入单个文件的原值",
                                        startAction = { ToolIcon(ToolGlyph.Process) },
                                        endActions = {
                                            if (selected == "")
                                                Icon(
                                                    check,
                                                    "已选中",
                                                    Modifier.size(21.dp),
                                                    tint = c.primary,
                                                )
                                        },
                                        insideMargin = PaddingValues(18.dp, 13.dp),
                                        onClick = { finish { pick("") } },
                                    )
                                }
                            }
                        }
                    itemsIndexed(results, key = { _, name -> name }) { i, name ->
                        val active = name == selected
                        val tint = if (active) c.primary else c.onSurface
                        val shape = MiCorners.group(i, results.lastIndex)
                        BasicComponent(
                            modifier = Modifier.clip(shape).background(c.surfaceContainer),
                            onClick = { finish { pick(name) } },
                            insideMargin = PaddingValues(18.dp, 13.dp),
                            startAction = {
                                Icon(
                                    fileIcon,
                                    null,
                                    Modifier.padding(end = 6.dp).size(20.dp),
                                    tint = if (active) tint else c.onSurfaceVariantSummary,
                                )
                            },
                            endActions = {
                                if (active) Icon(check, "已选中", Modifier.size(21.dp), tint = tint)
                            },
                        ) {
                            MiText(
                                name,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                color = tint,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiSheetHeader(title: String, close: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        MiText(
            title,
            Modifier.padding(horizontal = 54.dp),
            style = MiuixTheme.textStyles.title3,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        MiText(
            "取消",
            Modifier.align(Alignment.CenterEnd)
                .clickable(onClick = close)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            color = MiuixTheme.colorScheme.primary,
            fontSize = 16.sp,
        )
    }
}
