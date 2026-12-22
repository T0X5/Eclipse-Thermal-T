package com.eclipse.thermal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun PerformanceNotice(mode: String?, onAction: () -> Unit) {
    if (LocalMi.current) {
        MiPerformanceNotice(mode, onAction)
        return
    }
    val c = MaterialTheme.colorScheme
    val linked = mode != null
    val name = modeNames[mode]
    Box(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = LocalDockSpace.current + 24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp, 32.dp, 10.dp, 10.dp),
                color = c.primaryContainer,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp, 26.dp, 26.dp, 10.dp),
                        color = c.primary,
                    ) {
                        Canvas(Modifier.size(72.dp)) {
                            val u = size.width / 72f
                            val arc = Stroke(4 * u, cap = StrokeCap.Round)
                            val start = Offset(16 * u, 18 * u)
                            val bounds = Size(40 * u, 40 * u)
                            drawArc(
                                c.onPrimary.copy(alpha = .4f),
                                150f,
                                240f,
                                false,
                                start,
                                bounds,
                                style = arc,
                            )
                            drawArc(c.onPrimary, 150f, 134f, false, start, bounds, style = arc)
                            val pivot = Offset(36 * u, 39 * u)
                            drawLine(
                                c.onPrimary,
                                pivot,
                                Offset(45 * u, 28 * u),
                                3.6f * u,
                                StrokeCap.Round,
                            )
                            drawCircle(c.onPrimary, 4 * u, pivot)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        if (!linked) "需要 Root 权限"
                        else if (name != null) "「$name」不支持性能调节" else "当前模式不支持性能调节",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = c.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (linked) "切换到「夏日限定」或「深度定制」后，即可调节频率和温度阈值。"
                        else "请在 KernelSU 中为「定制温控」授权，然后重试。",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = c.onPrimaryContainer.copy(alpha = .84f),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp, 10.dp, 32.dp, 32.dp),
                color = c.surfaceContainerHigh,
            ) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp),
                ) {
                    Text(
                        if (linked) "前往温控页" else "重试连接",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
