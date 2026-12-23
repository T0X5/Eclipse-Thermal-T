@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.eclipse.thermal

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector

@Composable
internal fun MaterialAbout(updates: AppUpdates, back: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("关于") },
                navigationIcon = {
                    IconButton(onClick = back) {
                        Icon(
                            remember { MiuixIcons.Symbol.Back.toImageVector(weight = 540f) },
                            "返回工具与设置",
                        )
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { insets ->
        LazyColumn(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(132.dp).drawWithCache {
                            val brush =
                                Brush.linearGradient(
                                    listOf(c.primaryContainer, c.tertiaryContainer)
                                )
                            val path =
                                Path().apply {
                                    val r = size.minDimension / 2f
                                    for (i in 0..240) {
                                        val a = i * Math.PI / 120
                                        val radius = r * (.94 + .06 * kotlin.math.cos(10 * a))
                                        val x = r + (radius * kotlin.math.cos(a)).toFloat()
                                        val y = r + (radius * kotlin.math.sin(a)).toFloat()
                                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                                    }
                                    close()
                                }
                            onDrawBehind { drawPath(path, brush) }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.eclipse_mono),
                            null,
                            Modifier.requiredSize(178.dp),
                            tint = c.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "定制温控",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = CircleShape, color = c.secondaryContainer) {
                        Text(
                            BuildConfig.VERSION_NAME,
                            Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            item {
                Column(
                    Modifier.widthIn(max = 540.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp, 26.dp, 6.dp, 6.dp),
                        color = c.surfaceContainer,
                    ) {
                        AuthorRow()
                    }
                    LinkRow(updates.label, true, update = true) { updates.check() }
                    LinkRow("在 GitHub 查看源码", true) { context.openProject() }
                    LinkRow("加入我们的 QQ 群聊", false) { context.openGroup() }
                }
            }
        }
    }
}

@Composable
private fun LinkRow(title: String, code: Boolean, update: Boolean = false, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bottom = if (code) 6.dp else 26.dp
    Surface(
        onClick = click,
        shape = RoundedCornerShape(6.dp, 6.dp, bottom, bottom),
        color = c.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                Modifier.size(42.dp),
                shape = if (code) RoundedCornerShape(14.dp) else CircleShape,
                color = if (code) c.primaryContainer else c.tertiaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (code)
                        Text(
                            if (update) "↑" else "</>",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    else
                        Spacer(
                            Modifier.size(24.dp).drawWithCache {
                                val u = size.width / 24f
                                val tail =
                                    Path().apply {
                                        moveTo(6 * u, 15 * u)
                                        lineTo(6 * u, 21 * u)
                                        lineTo(13 * u, 16 * u)
                                        close()
                                    }
                                onDrawBehind {
                                    drawRoundRect(
                                        c.onTertiaryContainer,
                                        Offset(2 * u, 3 * u),
                                        androidx.compose.ui.geometry.Size(20 * u, 15 * u),
                                        androidx.compose.ui.geometry.CornerRadius(6 * u),
                                    )
                                    drawPath(tail, c.onTertiaryContainer)
                                    for (i in 0..2) drawCircle(
                                        c.tertiaryContainer,
                                        1.15f * u,
                                        Offset((7 + 5 * i) * u, 10.5f * u),
                                    )
                                }
                            }
                        )
                }
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("↗", style = MaterialTheme.typography.titleLarge, color = c.onSurfaceVariant)
        }
    }
}
