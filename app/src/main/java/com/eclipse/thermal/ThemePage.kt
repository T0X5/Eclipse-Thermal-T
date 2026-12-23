package com.eclipse.thermal

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.Switch as MiSwitch
import top.yukonga.miuix.kmp.blur.*

@Composable
internal fun ThemeEntry(vm: Dashboard, open: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val summary =
        listOfNotNull(
                if (vm.miuix) "MIUIX" else "MD3E",
                if (vm.monet) "Monet" else null,
                when {
                    vm.glass -> "液态玻璃"
                    vm.floating -> "悬浮底栏"
                    vm.blurBar -> "模糊底栏"
                    else -> null
                },
            )
            .joinToString(" · ")
    if (LocalMi.current)
        MiSection {
            MiRow(
                title = "主题设置",
                startAction = { ToolIcon(ToolGlyph.Theme) },
                summary = summary,
                onClick = open,
                insideMargin = PaddingValues(20.dp, 15.dp),
                endActions = { MiNext() },
            )
        }
    else
        Surface(onClick = open, shape = RoundedCornerShape(26.dp), color = c.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Canvas(Modifier.size(40.dp)) {
                    drawCircle(c.primaryContainer)
                    val u = size.width / 40f
                    drawCircle(c.primary, u * 7, Offset(16 * u, 16 * u))
                    drawCircle(c.tertiary, u * 6, Offset(24 * u, 23 * u))
                    drawCircle(c.onPrimaryContainer, 2.5f * u, Offset(14 * u, 26 * u))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "主题设置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
                Text("›", fontSize = 24.sp, color = c.onSurfaceVariant)
            }
        }
}

@Composable
internal fun EffectRow(
    glyph: ToolGlyph,
    name: String,
    summary: String,
    on: Boolean,
    enabled: Boolean = true,
    change: (Boolean) -> Unit,
) {
    if (LocalMi.current)
        MiRow(
            title = name,
            startAction = { ToolIcon(glyph, enabled) },
            summary = summary,
            enabled = enabled,
            insideMargin = PaddingValues(20.dp, 14.dp),
            onClick = { change(!on) },
            endActions = { MiSwitch(on, null, enabled = enabled) },
        )
    else
        Row(
            Modifier.fillMaxWidth()
                .toggleable(
                    value = on,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = change,
                )
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToolIcon(glyph, enabled)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(on, null, enabled = enabled)
        }
}

@Composable
internal fun ThemePage(vm: Dashboard, back: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val mi = LocalMi.current
    val support = glassAvailable
    val previewSource =
        if (support && vm.blurBar) rememberLayerBackdrop(backgroundColor = c.surface) else null
    var tab by remember { mutableIntStateOf(titles.lastIndex) }
    Column(Modifier.fillMaxSize().background(c.surface)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) {
                Canvas(Modifier.size(24.dp).semantics { contentDescription = "返回工具与设置" }) {
                    val u = size.width / 24f
                    fun x(value: Float) =
                        if (layoutDirection == LayoutDirection.Rtl) size.width - value * u
                        else value * u
                    fun stroke(a: Float, b: Float) =
                        drawLine(
                            c.onSurface,
                            Offset(x(4f), 12 * u),
                            Offset(x(a), b * u),
                            2 * u,
                            StrokeCap.Round,
                        )
                    stroke(20f, 12f)
                    stroke(11f, 5f)
                    stroke(11f, 19f)
                }
            }
            Text(
                "主题设置",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (mi) FontWeight.Medium else FontWeight.SemiBold,
            )
        }
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (mi) 12.dp else 16.dp)
                .padding(top = 6.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ThemeSettings(vm)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mi) ToolHeading("底部导航")
                else
                    Text(
                        "底部导航",
                        Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.primary,
                    )
                Box(
                    Modifier.fillMaxWidth()
                        .height(114.dp)
                        .clip(if (mi) MiCorners.cardShape else RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        Modifier.matchParentSize()
                            .then(
                                if (previewSource != null) Modifier.layerBackdrop(previewSource)
                                else Modifier
                            )
                    ) {
                        drawRect(
                            Brush.linearGradient(
                                listOf(
                                    c.secondaryContainer,
                                    c.surfaceContainerHighest,
                                    c.primaryContainer,
                                )
                            )
                        )
                        drawCircle(
                            c.primary.copy(.46f),
                            size.height * .58f,
                            Offset(size.width * .24f, size.height * .79f),
                        )
                        drawCircle(
                            c.tertiary.copy(.64f),
                            size.height * .53f,
                            Offset(size.width * .74f, size.height * .16f),
                        )
                        drawLine(
                            c.surface.copy(.65f),
                            Offset(size.width * .45f, 0f),
                            Offset(size.width * .64f, size.height),
                            size.height * .1f,
                        )
                    }
                    if (vm.floating || vm.blurBar)
                        Dock(vm, previewSource, tab, titles, preview = true) { tab = it }
                    else if (mi) MiNavigation(tab, titles, preview = true) { tab = it }
                    else
                        NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0)) {
                            titles.forEachIndexed { i, t ->
                                NavigationBarItem(
                                    tab == i,
                                    { tab = i },
                                    { Mark(i) },
                                    label = { Text(t) },
                                )
                            }
                        }
                }
                AdaptiveCard {
                    Column {
                        EffectRow(ToolGlyph.Floating, "悬浮底栏", "左右滑动底栏，松手切换页面", vm.floating) {
                            vm.useFloating(it)
                        }
                        EffectRow(
                            ToolGlyph.Blur,
                            "背景模糊",
                            if (support) "实时模糊底栏后方的内容" else "需要 Android 13 及以上",
                            vm.blurBar,
                            support,
                        ) {
                            vm.setBlur(it)
                        }
                        EffectRow(
                            ToolGlyph.Glass,
                            "液态玻璃",
                            if (support) "开启悬浮与模糊，加入边缘折射和高光" else "此设备不支持运行时着色器",
                            vm.glass,
                            support,
                        ) {
                            vm.useGlass(it)
                        }
                    }
                }
                AdaptiveCard {
                    Column {
                        EffectRow(
                            ToolGlyph.BackGesture,
                            "预测性返回手势",
                            "启用对预测性返回手势的支持",
                            vm.swipeBack,
                            change = vm::useSwipeBack,
                        )
                        PageScaleSetting(vm)
                    }
                }
            }
        }
    }
}
