package com.eclipse.thermal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun expandedSheetState() =
    rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))

@Composable
fun Block(content: @Composable ColumnScope.() -> Unit) {
    if (LocalMi.current) {
        MiSection(content)
        return
    }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pick(
    label: String,
    options: List<Pair<String, String>>,
    value: String,
    onPick: (String) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val selected = options.firstOrNull { it.first == value }?.second
    if (LocalMi.current)
        top.yukonga.miuix.kmp.basic.BasicComponent(
            title = label,
            enabled = options.isNotEmpty(),
            onClick = {
                focus.clearFocus()
                show = true
            },
            insideMargin = PaddingValues(vertical = 14.dp, horizontal = 20.dp),
            endActions = {
                Text(
                    (selected ?: "请选择") + "  ›",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 188.dp),
                )
            },
        )
    else
        Surface(
            onClick = {
                focus.clearFocus()
                show = true
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.surfaceContainerHighest,
            enabled = options.isNotEmpty(),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        selected ?: "请选择",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("⌄", fontSize = 22.sp, color = colors.primary)
            }
        }
    if (show) {
        var query by remember { mutableStateOf("") }
        val filtered =
            remember(options, query) { options.filter { it.second.contains(query.trim(), true) } }
        val state = rememberLazyListState(maxOf(0, options.indexOfFirst { it.first == value } - 1))
        AppSheet(onDismissRequest = { show = false }) { finish ->
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 14.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(onClick = { finish { show = false } }) { Text("取消") }
                }
                if (options.size > 6 && LocalMi.current) {
                    val search =
                        androidx.compose.foundation.text.input.rememberTextFieldState(query)
                    LaunchedEffect(search.text) {
                        query = search.text.toString()
                        state.requestScrollToItem(0)
                    }
                    top.yukonga.miuix.kmp.basic.TextField(
                        cornerRadius = MiCorners.inset,
                        state = search,
                        modifier = Modifier.fillMaxWidth(),
                        label = "搜索$label",
                        useLabelAsPlaceholder = true,
                    )
                } else if (options.size > 6)
                    OutlinedTextField(
                        query,
                        {
                            query = it
                            state.requestScrollToItem(0)
                        },
                        Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = CircleShape,
                        placeholder = { Text("搜索$label") },
                        trailingIcon = {
                            if (query.isNotEmpty())
                                TextButton(
                                    onClick = {
                                        query = ""
                                        state.requestScrollToItem(0)
                                    }
                                ) {
                                    Text("清空")
                                }
                        },
                    )
                if (filtered.isEmpty()) Text("没有匹配项", Modifier.padding(18.dp))
                LazyColumn(
                    Modifier.heightIn(max = 420.dp),
                    state = state,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered) { (id, title) ->
                        if (LocalMi.current)
                            MiOption(title, id == value) {
                                finish {
                                    show = false
                                    onPick(id)
                                }
                            }
                        else
                            Surface(
                                onClick = {
                                    finish {
                                        show = false
                                        onPick(id)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color =
                                    if (id == value) colors.primaryContainer
                                    else colors.surfaceContainerHigh,
                            ) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .heightIn(min = 54.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        title,
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    if (id == value) Text("✓", fontWeight = FontWeight.Bold)
                                }
                            }
                    }
                }
            }
        }
    }
}
