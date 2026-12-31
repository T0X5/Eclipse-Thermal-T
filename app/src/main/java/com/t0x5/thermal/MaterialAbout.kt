@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.t0x5.thermal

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
                        "定制温控T",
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
                        Column {
                            AuthorRow()
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            MaintainerRow()
                        }
                    }
                    LinkRow(updates.label, update = true) { updates.check() }
                    LinkRow(updates.upstreamLabel, update = true) { updates.checkUpstream() }
                    LinkRow("在 GitHub 查看源码", last = true) { context.openProject() }
                }
            }
        }
    }
}

@Composable
private fun LinkRow(title: String, update: Boolean = false, last: Boolean = false, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bottom = if (last) 26.dp else 6.dp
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
                shape = RoundedCornerShape(14.dp),
                color = c.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        if (update) "↑" else "</>",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("↗", style = MaterialTheme.typography.titleLarge, color = c.onSurfaceVariant)
        }
    }
}
