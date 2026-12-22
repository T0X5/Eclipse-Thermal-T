package com.eclipse.thermal

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
internal fun OfficialEditor(openHome: () -> Unit) {
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    val title = "正在使用官方温控"
    val note = "当前没有可编辑的自定义配置。切换到定制模式后，即可在这里编辑。"
    Box(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (mi) 12.dp else 16.dp)
            .padding(top = 8.dp, bottom = LocalDockSpace.current + 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            AdaptiveCard {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(66.dp)
                            .background(
                                c.primaryContainer,
                                if (mi) CircleShape else RoundedCornerShape(24.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (mi)
                            Icon(
                                remember {
                                    MiuixIcons.Symbol.Document.toImageVector(weight = 540f)
                                },
                                null,
                                Modifier.size(32.dp),
                                tint = c.primary,
                            )
                        else
                            CompositionLocalProvider(
                                androidx.compose.material3.LocalContentColor provides
                                    c.onPrimaryContainer
                            ) {
                                Mark(2)
                            }
                    }
                    Spacer(Modifier.height(18.dp))
                    if (mi)
                        MiText(
                            title,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.onSurface,
                        )
                    else Text(title, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    if (mi)
                        MiText(
                            note,
                            color = c.onSurfaceVariant,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center,
                        )
                    else
                        Text(
                            note,
                            color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    Spacer(Modifier.height(22.dp))
                    ActionButton(
                        "前往温控页",
                        true,
                        Modifier.widthIn(min = 160.dp).heightIn(min = 46.dp),
                        click = openHome,
                    )
                }
            }
        }
    }
}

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
    val results = remember(names, filter) { names.orEmpty().filter { it.contains(filter, true) } }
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
    AppSheet(onDismissRequest = close) {
        Column(
            Modifier.fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MiSheetHeader(if (performance) "编辑范围" else "选择配置文件", close)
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
            key(source, scene, filter) {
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
                                        onClick = { pick("") },
                                    )
                                }
                            }
                        }
                    itemsIndexed(results, key = { _, name -> name }) { i, name ->
                        val active = name == selected
                        val tint = if (active) c.primary else c.onSurface
                        val top = if (i == 0) MiCorners.card else 0.dp
                        val bottom = if (i == results.lastIndex) MiCorners.card else 0.dp
                        val shape = RoundedCornerShape(top, top, bottom, bottom)
                        BasicComponent(
                            modifier = Modifier.clip(shape).background(c.surfaceContainer),
                            onClick = { pick(name) },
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
