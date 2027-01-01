package com.t0x5.thermal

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
internal fun Home(vm: Dashboard) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val temp = remember { mutableIntStateOf(-999) }
    val level = remember { mutableIntStateOf(-1) }
    val charging = remember { mutableStateOf(false) }
    val lifecycle =
        checkNotNull(androidx.compose.ui.platform.LocalView.current.findViewTreeLifecycleOwner())
            .lifecycle
    val scope = rememberCoroutineScope()
    DisposableEffect(context, lifecycle) {
        fun update(intent: Intent?) {
            val raw = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -999) ?: -999
            if (raw > 0) {
                temp.intValue = raw
            } else {
                scope.launch(Dispatchers.IO) {
                    val sysTemp = runCatching {
                        java.io.File("/sys/class/power_supply/battery/temp").readText().trim().toInt()
                    }.getOrNull()
                    if (sysTemp != null && sysTemp > 0) withContext(Dispatchers.Main) { temp.intValue = sysTemp }
                }
            }
            val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (rawLevel >= 0 && scale > 0) {
                level.intValue = (rawLevel * 100 / scale).coerceIn(0, 100)
            } else {
                scope.launch(Dispatchers.IO) {
                    val sysLevel = runCatching {
                        java.io.File("/sys/class/power_supply/battery/capacity").readText().trim().toInt()
                    }.getOrNull()
                    if (sysLevel != null) withContext(Dispatchers.Main) {
                        level.intValue = sysLevel.coerceIn(0, 100)
                    }
                }
            }
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            charging.value =
                plugged != 0 ||
                    status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
        }
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) = update(intent)
            }
        val listener =
            object : androidx.lifecycle.DefaultLifecycleObserver {
                private var registered = false

                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                    if (!registered) {
                        val sticky = ContextCompat.registerReceiver(
                            context,
                            receiver,
                            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                            ContextCompat.RECEIVER_EXPORTED,
                        )
                        registered = true
                        update(sticky)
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
        MiHome(vm, temp, level, charging)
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
                    Text(
                        if (level.intValue >= 0) "电池温度 · ${level.intValue}%"
                        else "电池温度",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                    )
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
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingRow(
                title = if (vm.switchingTo == "official") "正在还原…" else "还原官方温控",
                note = if (!vm.linked) "连接 Root 后可用" else if (!vm.needsRestore) "当前已是官方温控" else "还原系统默认温控配置",
                actionLabel = "还原",
                kind = 0,
                leadingIcon = { ThermalIcon(ThermalAction.Restore) },
                enabled = vm.linked && !vm.modeBlocked && !vm.conflict && vm.needsRestore,
                click = { vm.apply("official") },
            )
            SettingRow(
                title = vm.factoryActionLabel(),
                note = "将当前配置应用为官方模板",
                actionLabel = "应用",
                kind = 1,
                leadingIcon = { ThermalIcon(ThermalAction.Template) },
                enabled = vm.linked && !vm.modeBlocked && !vm.conflict && (vm.mode != "factory" || vm.edited),
                click = { vm.apply("factory") },
            )
            SettingRow(
                title = "去除充电调控",
                note = "移除配置中的充电调控段",
                actionLabel = "移除",
                kind = 2,
                leadingIcon = { ThermalIcon(ThermalAction.Charge) },
                enabled = vm.linked && !vm.busy && !vm.conflict,
                click = {
                    vm.work {
                        val result = vm.api.call("removeChargeControl") as org.json.JSONObject
                        val sections = result.optInt("sections", 0)
                        vm.refresh()
                        vm.message = if (sections == 0) "没有找到充电调控段，无需修改" else "已移除 $sections 个充电调控段"
                    }
                },
            )
        }
    }
}

private enum class ThermalAction { Restore, Template, Charge }

@Composable
private fun ThermalIcon(action: ThermalAction) {
    val c = MaterialTheme.colorScheme
    val (background, ink) = when (action) {
        ThermalAction.Restore -> c.primaryContainer to c.onPrimaryContainer
        ThermalAction.Template -> c.tertiaryContainer to c.onTertiaryContainer
        ThermalAction.Charge -> c.secondaryContainer to c.onSecondaryContainer
    }
    Surface(shape = CircleShape, color = background) {
        Canvas(Modifier.size(40.dp).padding(9.dp)) {
            val u = size.minDimension / 24f
            val pen = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Float, y: Float, a: Float, b: Float) =
                drawLine(ink, Offset(x * u, y * u), Offset(a * u, b * u), pen.width, StrokeCap.Round)
            when (action) {
                ThermalAction.Restore -> {
                    drawArc(ink, -135f, 270f, false, Offset(2*u, 2*u), Size(20*u, 20*u), style = pen)
                    line(4.9f, 1.5f, 4.9f, 6f)
                    line(4.9f, 6f, 9f, 6f)
                    line(12f, 7f, 12f, 15f)
                    drawCircle(ink, 2.6f*u, Offset(12*u, 15*u))
                }
                ThermalAction.Template -> {
                    drawRoundRect(ink, Offset(4*u, 2*u), Size(16*u, 20*u), CornerRadius(3*u), style = pen)
                    line(8f, 7f, 16f, 7f)
                    line(8f, 11f, 11f, 11f)
                    line(9f, 16f, 11f, 18f)
                    line(11f, 18f, 16f, 13f)
                }
                ThermalAction.Charge -> {
                    drawRoundRect(ink, Offset(2*u, 6*u), Size(17*u, 12*u), CornerRadius(3*u), style = pen)
                    line(22f, 10f, 22f, 14f)
                    line(7f, 12f, 14f, 12f)
                }
            }
        }
    }
}

@Composable
internal fun BatteryReading(temp: IntState) {
    val n = temp.intValue
    val value = if (n == -999) "—" else (n / 10f).toString()
    if (LocalMi.current)
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Text(
                value,
                Modifier.alignByBaseline(),
                fontWeight = FontWeight.SemiBold,
                fontSize = 40.sp,
                lineHeight = 46.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            top.yukonga.miuix.kmp.basic.Text(
                "°C",
                Modifier.alignByBaseline().padding(start = 1.dp),
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = .58f),
            )
        }
    else Text("$value°", fontSize = 56.sp, fontWeight = FontWeight.Bold, letterSpacing = (-3).sp)
}

internal fun Dashboard.factoryActionLabel() =
    when {
        switchingTo == "factory" -> "正在应用官方模板…"
        mode == "factory" && !edited -> "已使用官方模板"
        else -> "使用官方模板"
    }
