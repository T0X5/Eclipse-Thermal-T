package com.eclipse.thermal

import android.content.*
import android.os.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
internal fun TemplateUpdateButton(vm: Dashboard) {
    if (vm.templateUpdate && vm.linked && !vm.conflict) {
        ActionButton("模板有更新 · 查看", !vm.busy, Modifier.fillMaxWidth(), primary = false) {
            vm.showTemplateUpdate = true
        }
    }
}

@Composable
internal fun Home(vm: Dashboard) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val temp = remember { mutableIntStateOf(-999) }
    val lifecycle =
        checkNotNull(androidx.compose.ui.platform.LocalView.current.findViewTreeLifecycleOwner())
            .lifecycle
    DisposableEffect(context, lifecycle) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    temp.intValue =
                        intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -999) ?: -999
                }
            }
        val listener =
            object : androidx.lifecycle.DefaultLifecycleObserver {
                private var registered = false

                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                    if (!registered) {
                        ContextCompat.registerReceiver(
                            context,
                            receiver,
                            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                            ContextCompat.RECEIVER_NOT_EXPORTED,
                        )
                        registered = true
                    }
                }

                fun release() {
                    if (registered) {
                        context.unregisterReceiver(receiver)
                        registered = false
                    }
                }

                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) = release()
            }
        lifecycle.addObserver(listener)
        onDispose {
            lifecycle.removeObserver(listener)
            listener.release()
        }
    }
    if (LocalMi.current) {
        MiHome(vm, temp)
        return
    }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = LocalDockSpace.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(shape = RoundedCornerShape(36.dp), color = colors.primaryContainer) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("电池温度", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    val running = vm.linked && vm.service == "running"
                    Surface(shape = CircleShape, color = colors.surface.copy(alpha = .62f)) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(
                                    if (running) colors.primary
                                    else if (vm.linked) colors.error else colors.outline
                                )
                            }
                            Text(
                                when {
                                    !vm.linked && vm.busy -> "检测中"
                                    !vm.linked -> "仅预览"
                                    running -> "服务运行中"
                                    else -> "服务未运行"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BatteryReading(temp)
                        Text(
                            if (vm.linked)
                                (modeNames[vm.mode] ?: "未知模式") +
                                    (if (vm.edited) " · 已编辑" else "") +
                                    vm.cooldownText
                            else if (vm.busy) "正在连接 Root…" else "尚未连接",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Box(
                        Modifier.size(88.dp).drawWithCache {
                            val r = size.minDimension / 2
                            val p = Path()
                            for (i in 0..360) {
                                val a = i * PI / 180
                                val b = r * (.91 + .085 * cos(12 * a))
                                val x = r + (b * cos(a)).toFloat()
                                val y = r + (b * sin(a)).toFloat()
                                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                            }
                            p.close()
                            onDrawBehind {
                                drawPath(p, colors.primary)
                                drawCircle(
                                    colors.primaryContainer,
                                    .31f * r,
                                    center + Offset(r * .16f, -r * .18f),
                                )
                                drawCircle(
                                    colors.tertiaryContainer,
                                    .10f * r,
                                    center + Offset(-r * .31f, r * .34f),
                                )
                            }
                        }
                    )
                }
            }
        }
        TemplateUpdateButton(vm)
        if (vm.conflict && vm.linked)
            Surface(color = colors.tertiaryContainer, shape = RoundedCornerShape(22.dp)) {
                Text("检测到 Eclipse 模块，当前只读。若要改用独立版，请先停用模块并重启。", Modifier.padding(16.dp))
            }
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        "机型",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        vm.marketName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                VerticalDivider(Modifier.height(32.dp), color = colors.outlineVariant)
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        "安卓版本",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        "Android ${Build.VERSION.RELEASE}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in row * 2..row * 2 + 1) {
                    val selected = vm.mode == modes[i].first && vm.linked
                    val radius by
                        animateDpAsState(
                            if (selected) 32.dp else 18.dp,
                            spring(dampingRatio = .72f),
                            label = "shape",
                        )
                    val tile by
                        animateColorAsState(
                            if (selected) colors.primary else colors.surfaceContainerHigh,
                            tween(195),
                            label = "tile",
                        )
                    val ink by
                        animateColorAsState(
                            if (selected) colors.onPrimary else colors.onSurface,
                            tween(160),
                            label = "tileText",
                        )
                    Surface(
                        onClick = {
                            if (!vm.linked) vm.connect()
                            else if (vm.conflict) vm.message = "请先停用原模块并重启"
                            else vm.apply(modes[i].first)
                        },
                        enabled = !vm.modeBlocked,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(radius),
                        color = tile,
                        contentColor = ink,
                    ) {
                        Column(Modifier.padding(17.dp)) {
                            Row {
                                Text(
                                    modes[i].first.uppercase(),
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    letterSpacing = 1.sp,
                                )
                                Text(
                                    when {
                                        vm.switchingTo == modes[i].first -> "…"
                                        selected -> "✓"
                                        else -> "↗"
                                    }
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                modes[i].second,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { vm.apply("official") },
            enabled = vm.linked && !vm.modeBlocked && !vm.conflict && vm.needsRestore,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                if (vm.switchingTo == "official") "正在恢复…"
                else if (vm.linked && !vm.needsRestore) "已使用官方温控" else "恢复官方温控"
            )
        }
        FilledTonalButton(
            onClick = { vm.apply("factory") },
            enabled =
                vm.linked && !vm.modeBlocked && !vm.conflict && (vm.mode != "factory" || vm.edited),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(vm.factoryActionLabel())
        }
    }
}

@Composable
internal fun BatteryReading(temp: IntState) {
    val n = temp.intValue
    val value = if (n == -999) "—" else (n / 10f).toString()
    if (LocalMi.current)
        top.yukonga.miuix.kmp.basic.Text(
            "$value°C",
            fontWeight = FontWeight.SemiBold,
            fontSize = 38.sp,
            lineHeight = 46.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    else Text("$value°", fontSize = 56.sp, fontWeight = FontWeight.Bold, letterSpacing = (-3).sp)
}

internal fun Dashboard.factoryActionLabel() =
    when {
        switchingTo == "factory" -> "正在应用官方模板…"
        mode == "factory" && !edited -> "已使用官方模板"
        else -> "使用官方模板"
    }
