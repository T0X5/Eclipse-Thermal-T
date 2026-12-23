package com.eclipse.thermal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun MaterialFileIcon(active: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = if (active) CircleShape else RoundedCornerShape(13.dp),
        color = if (active) c.primary else c.secondaryContainer,
        modifier = Modifier.size(38.dp),
    ) {
        val ink = if (active) c.onPrimary else c.onSecondaryContainer
        Canvas(Modifier.padding(8.dp)) {
            val u = size.width / 24f
            fun line(x: Int, y: Int, a: Int, b: Int) =
                drawLine(ink, Offset(x * u, y * u), Offset(a * u, b * u), 2 * u, StrokeCap.Round)
            if (active) {
                line(4, 12, 10, 18)
                line(10, 18, 20, 6)
            } else {
                line(5, 3, 14, 3)
                line(14, 3, 19, 8)
                line(19, 8, 19, 21)
                line(19, 21, 5, 21)
                line(5, 21, 5, 3)
                line(9, 12, 15, 12)
                line(9, 16, 13, 16)
            }
        }
    }
}

@Composable
private fun ScopeFilter(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    modifier: Modifier,
    change: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    var open by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Box(modifier) {
        Surface(
            onClick = {
                focus.clearFocus()
                open = true
            },
            color = c.secondaryContainer,
            shape = RoundedCornerShape(20.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.onSecondaryContainer.copy(alpha = .75f),
                    )
                    Text(
                        options.firstOrNull { it.first == selected }?.second ?: "请选择",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text("▾", style = MaterialTheme.typography.titleMedium)
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(20.dp),
        ) {
            options.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name, color = if (selected == id) c.primary else c.onSurface) },
                    trailingIcon = { if (id == selected) Text("✓", color = c.primary) },
                    onClick = {
                        open = false
                        change(id)
                    },
                )
            }
        }
    }
}

@Composable
internal fun MaterialPicker(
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
    performance: Boolean,
    query: TextFieldState,
    results: List<String>,
    pick: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val filter = query.text.toString().trim()
    AppSheet(onDismissRequest = close) { finish ->
        Column(
            Modifier.fillMaxWidth()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (performance) "编辑范围" else "选择配置文件",
                    Modifier.weight(1f).padding(start = 6.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = { finish(close) }) { Text("取消") }
            }
            TextField(
                state = query,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索文件名") },
                lineLimits = TextFieldLineLimits.SingleLine,
                shape = CircleShape,
                colors =
                    TextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceContainerHighest,
                        unfocusedContainerColor = c.surfaceContainerHighest,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                leadingIcon = {
                    Canvas(Modifier.size(22.dp)) {
                        val u = size.width / 24
                        drawCircle(
                            c.onSurfaceVariant,
                            7 * u,
                            Offset(10 * u, 10 * u),
                            style = Stroke(2 * u),
                        )
                        drawLine(
                            c.onSurfaceVariant,
                            Offset(15 * u, 15 * u),
                            Offset(21 * u, 21 * u),
                            2 * u,
                            StrokeCap.Round,
                        )
                    }
                },
                trailingIcon = {
                    if (query.text.isNotEmpty())
                        TextButton(onClick = { query.edit { replace(0, length, "") } }) {
                            Text("清空")
                        }
                },
            )
            key(filter) {
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    item(key = "filters") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sources.size > 1)
                                ScopeFilter(
                                    if (performance) "写入位置" else "来源",
                                    sources,
                                    source,
                                    Modifier.weight(1f),
                                    changeSource,
                                )
                            ScopeFilter("场景", scenes, scene, Modifier.weight(1f), changeScene)
                        }
                    }
                    item(key = "count") {
                        Text(
                            when {
                                error.isNotBlank() -> error
                                names == null -> "正在读取配置…"
                                results.isEmpty() -> if (filter.isEmpty()) "该场景暂无配置" else "没有匹配的文件"
                                else -> "配置文件 · ${results.size}"
                            },
                            Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            color = if (error.isBlank()) c.onSurfaceVariant else c.error,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (performance && !names.isNullOrEmpty() && filter.isEmpty())
                        item(key = "batch") {
                            Surface(
                                onClick = { finish { pick("") } },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
                                shape = RoundedCornerShape(24.dp),
                                color =
                                    if (selected == "") c.primaryContainer else c.tertiaryContainer,
                            ) {
                                Row(
                                    Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (selected == "") MaterialFileIcon(true) else Mark(3)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "批量调节 · 全部 ${names.size} 个文件",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            "仅修改填写的参数，不载入单个文件的原值",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    itemsIndexed(results, key = { _, name -> name }) { i, name ->
                        val active = name == selected
                        val top = if (i == 0) 24.dp else 6.dp
                        val bottom = if (i == results.lastIndex) 24.dp else 6.dp
                        Surface(
                            selected = active,
                            onClick = { finish { pick(name) } },
                            shape = RoundedCornerShape(top, top, bottom, bottom),
                            color = if (active) c.primaryContainer else c.surfaceContainerHigh,
                        ) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MaterialFileIcon(active)
                                Text(
                                    name,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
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
}
