package com.t0x5.thermal

import android.os.Build
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiButtons
import top.yukonga.miuix.kmp.basic.Card as MiCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiCards
import top.yukonga.miuix.kmp.basic.Icon as MiIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiIconButton
import top.yukonga.miuix.kmp.basic.RadioButton as MiRadio
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun MiSection(content: @Composable ColumnScope.() -> Unit) {
    MiCard(
        Modifier.fillMaxWidth(),
        cornerRadius = MiCorners.card,
        insideMargin = PaddingValues(0.dp),
        content = content,
    )
}

@Composable
internal fun MiHeader(
    behavior: top.yukonga.miuix.kmp.basic.ScrollBehavior?,
    title: String,
    enabled: Boolean,
    undo: (() -> Unit)?,
    save: (() -> Unit)?,
    reload: () -> Unit,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
) {
    val c = MiuixTheme.colorScheme
    @Composable
    fun action(icon: ImageVector, name: String, tint: Color, click: () -> Unit) {
        MiIconButton(onClick = click, enabled = enabled, minWidth = 44.dp, minHeight = 44.dp) {
            MiIcon(
                icon,
                name,
                Modifier.size(23.dp),
                tint = if (enabled) tint else c.onSurfaceVariantSummary,
            )
        }
    }
    @Composable
    fun controls() {
        if (undo != null)
            action(
                remember { MiuixIcons.Symbol.Undo.toImageVector(weight = 620f) },
                "撤销",
                c.onSurface,
                undo,
            )
        if (save != null)
            action(
                remember { MiuixIcons.Symbol.Ok.toImageVector(weight = 620f) },
                "保存",
                c.primary,
                save,
            )
        else
            action(
                remember { MiuixIcons.Symbol.Refresh.toImageVector(weight = 620f) },
                "刷新",
                c.onSurface,
                reload,
            )
    }
    top.yukonga.miuix.kmp.glass.GlassTopAppBar(
        title = title,
        largeTitle = title,
        backdrop = backdrop,
        progressiveBlur = backdrop != null,
        expandable = true,
        scrollBehavior = behavior,
        defaultWindowInsetsPadding = false,
        actions = { controls() },
    )
}

@Composable
private fun DeviceValue(icon: ImageVector, name: String, detail: String) {
    val c = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 39.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MiIcon(icon, null, Modifier.size(20.dp), tint = miInk())
        MiText(name, fontSize = 14.sp, color = c.onSurfaceVariantSummary)
        MiText(
            detail,
            Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = c.onSurface,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun ModeTile(
    vm: Dashboard,
    index: Int,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier,
) {
    val (id, name) = modes[index]
    val c = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val selected = vm.linked && vm.mode == id
    val pending = vm.switchingTo == id
    val style = HomeStyles.mode(id)
    val accent = Color(HomeStyles.modeAccent(id, dark) ?: 0xFF8B9BFF)
    val danger = id == "danger"
    val targetColor =
        lerp(
            c.surfaceContainer,
            accent,
            when {
                selected && danger -> if (dark) .46f else .28f
                selected -> if (dark) .30f else .20f
                else -> if (dark) .09f else .06f
            },
        )
    val color by
        androidx.compose.animation.animateColorAsState(
            targetColor,
            animationSpec = androidx.compose.animation.core.tween(175),
            label = "modeColor",
        )
    val tint by
        androidx.compose.animation.animateColorAsState(
            when {
                selected && danger -> if (dark) Color(0xFFFFE3E0) else Color(0xFF7F1D1D)
                selected -> accent
                else -> c.onSurface
            },
            animationSpec = androidx.compose.animation.core.tween(175),
            label = "modeInk",
        )
    val shape = RoundedCornerShape(MiCorners.tile)
    MiCard(
        modifier =
            modifier
                .then(
                    if (selected)
                        Modifier.border(
                            if (danger) 1.5.dp else 1.dp,
                            accent.copy(
                                alpha =
                                    if (danger) (if (dark) .82f else .66f)
                                    else (if (dark) .46f else .36f)
                            ),
                            shape,
                        )
                    else Modifier
                )
                .semantics { this.selected = selected },
        cornerRadius = MiCorners.tile,
        insideMargin = PaddingValues(0.dp),
        colors = MiCards.defaultColors(color = color, contentColor = tint),
        pressFeedbackType = if (enabled) PressFeedbackType.Sink else PressFeedbackType.None,
        showIndication = enabled,
        onClick = if (enabled) ({ vm.apply(id) }) else null,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (danger && selected) accent
                            else accent.copy(alpha = if (selected) .24f else .14f)
                        )
                        .border(
                            1.dp,
                            accent.copy(
                                alpha =
                                    if (danger) (if (selected) .9f else .34f)
                                    else (if (selected) .42f else .18f)
                            ),
                            RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    MiIcon(
                        icon,
                        null,
                        Modifier.size(22.dp),
                        tint = if (danger && selected) Color.White else accent,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (pending) MiText("切换中", fontSize = 12.sp, color = accent)
                else
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selected,
                        enter =
                            androidx.compose.animation.fadeIn(
                                androidx.compose.animation.core.tween(115)
                            ) +
                                androidx.compose.animation.scaleIn(
                                    androidx.compose.animation.core.spring(.74f, 650f),
                                    initialScale = .68f,
                                ),
                        exit =
                            androidx.compose.animation.fadeOut(
                                androidx.compose.animation.core.tween(80)
                            ),
                    ) {
                        Box(
                            Modifier.size(22.dp)
                                .background(
                                    if (danger) accent else accent.copy(alpha = .20f),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiIcon(
                                remember { MiuixIcons.Symbol.Ok.toImageVector(weight = 620f) },
                                "已选中",
                                Modifier.size(15.dp),
                                tint = if (danger) Color.White else accent,
                            )
                        }
                    }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiText(
                    name,
                    Modifier.weight(1f),
                    fontSize = 17.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Medium,
                    color = tint,
                )
                TierBars(style?.tier ?: 0, accent, selected)
            }
        }
    }
}

@Composable
private fun TierBars(count: Int, accent: Color, selected: Boolean) {
    Row(
        modifier = Modifier.padding(bottom = 3.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (i in 1..4) {
            val on = i <= count
            Box(
                Modifier.width(4.dp)
                    .height((6 + i * 3).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        accent.copy(
                            alpha =
                                when {
                                    on -> if (selected) 1f else .85f
                                    else -> .18f
                                }
                        )
                    )
            )
        }
    }
}

@Composable
private fun rememberTilt(): State<Offset> {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = view.findViewTreeLifecycleOwner()?.lifecycle
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, lifecycle) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var sx = 0f
        var sy = 0f
        var lastAt = 0L
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
                    val now = System.nanoTime()
                    if (now - lastAt < 33_000_000L) return
                    lastAt = now
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val norm = kotlin.math.sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1f)
                    val tx = (ax / norm).coerceIn(-1f, 1f)
                    val ty = (az / norm).coerceIn(-1f, 1f)
                    sx += (tx - sx) * .26f
                    sy += (ty - sy) * .26f
                    tilt.value = Offset(sx, sy)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
        var registered = false
        fun start() {
            if (!registered && manager != null && sensor != null) {
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
                registered = true
            }
        }

        fun stop() {
            if (registered) {
                manager?.unregisterListener(listener)
                registered = false
            }
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> start()
                    Lifecycle.Event.ON_STOP -> stop()
                    else -> Unit
                }
            }
        lifecycle?.addObserver(observer)
        if (lifecycle == null || lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        onDispose {
            lifecycle?.removeObserver(observer)
            stop()
        }
    }
    return tilt
}

@Composable
private fun BatteryWater(
    level: Int,
    color: Color,
    dark: Boolean,
    charging: Boolean,
    tilt: State<Offset>,
    modifier: Modifier = Modifier,
) {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(level) {
        val target = if (level < 0) 0f else level.coerceIn(0, 100) / 100f
        fill.animateTo(target, tween(durationMillis = 2400, easing = FastOutSlowInEasing))
    }
    val speed by
        animateFloatAsState(
            targetValue = if (charging) 2.6f else 1f,
            animationSpec = tween(500),
            label = "batteryWaterSpeed",
        )
    val phase = remember { mutableFloatStateOf(0f) }
    val sweepPhase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val motion = coroutineContext[MotionDurationScale]
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (last != 0L) {
                val dt = ((now - last) / 1e9f).coerceIn(0f, .05f)
                val factor = motion?.scaleFactor ?: 1f
                if (factor > 0f) {
                    val t0 = tilt.value
                    val agitation =
                        1f +
                            .45f *
                                kotlin.math.min(
                                    1f,
                                    kotlin.math.abs(t0.x) + kotlin.math.abs(t0.y),
                                )
                    phase.floatValue =
                        (phase.floatValue + dt * speed * agitation * factor / 5.2f) % 1f
                    sweepPhase.floatValue = (sweepPhase.floatValue + dt * factor / 8f) % 1f
                }
            }
            last = now
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val fraction = fill.value
        if (fraction <= 0.001f || w <= 0f || h <= 0f) return@Canvas
        val t = tilt.value
        val ty = t.y.coerceIn(-1f, 1f)
        val surface = h * (1f - fraction) - ty * h * .14f * fraction
        val amp =
            (h * .05f).coerceIn(4.dp.toPx(), 11.dp.toPx()) * (1f + .40f * kotlin.math.abs(ty))
        val tau = (2.0 * Math.PI).toFloat()
        val p = phase.floatValue
        val slope = t.x.coerceIn(-1f, 1f) * h * .38f
        val steps = 44

        fun height(x: Float, cycles: Float, dir: Float, offset: Float, scale: Float): Float =
            surface +
                offset +
                slope * (x / w - .5f) +
                amp *
                    scale *
                    kotlin.math.sin(tau * (cycles * x / w + dir * p) + .6f)

        fun wave(
            cycles: Float,
            dir: Float,
            offset: Float,
            scale: Float,
            closed: Boolean,
        ): Path {
            val path = Path()
            path.moveTo(0f, height(0f, cycles, dir, offset, scale))
            for (i in 1..steps) {
                val x = w * i / steps
                path.lineTo(x, height(x, cycles, dir, offset, scale))
            }
            if (closed) {
                path.lineTo(w, h)
                path.lineTo(0f, h)
                path.close()
            }
            return path
        }

        val shallow = lerp(color, Color.White, if (dark) .15f else .22f)
        val deep = lerp(color, Color.Black, if (dark) .20f else .10f)
        val lift = if (charging) .06f else 0f
        drawPath(
            wave(1.15f, 1f, 0f, 1.15f, true),
            brush =
                Brush.verticalGradient(
                    listOf(
                        shallow.copy(alpha = ((if (dark) .28f else .20f) + lift).coerceAtMost(.62f)),
                        deep.copy(alpha = ((if (dark) .44f else .32f) + lift).coerceAtMost(.7f)),
                    ),
                    startY = surface - amp,
                    endY = h,
                ),
        )
        val front = wave(1.65f, -1f, amp * .55f, .82f, true)
        drawPath(
            front,
            brush =
                Brush.verticalGradient(
                    listOf(
                        color.copy(alpha = ((if (dark) .42f else .30f) + lift).coerceAtMost(.72f)),
                        deep.copy(alpha = ((if (dark) .56f else .44f) + lift).coerceAtMost(.78f)),
                    ),
                    startY = surface,
                    endY = h,
                ),
        )
        val crestLine = wave(1.65f, -1f, amp * .55f, .82f, false)
        drawPath(
            crestLine,
            color = Color.White.copy(alpha = if (dark) .20f else .40f),
            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            crestLine,
            color =
                (if (dark) lerp(color, Color.White, .35f) else lerp(color, Color.Black, .16f))
                    .copy(alpha = if (charging) .78f else if (dark) .50f else .46f),
            style = Stroke(width = 1.2.dp.toPx()),
        )
        if (charging) {
            // Moving light band sweeping across the water to signal charging.
            val sp = sweepPhase.floatValue
            val eased = sp * sp * (3f - 2f * sp)
            val cx = w * (eased * 2.2f - .6f)
            val band = w * .27f
            val skew = h * .55f
            val bandPath =
                Path().apply {
                    moveTo(cx - band, surface - amp)
                    lineTo(cx + band, surface - amp)
                    lineTo(cx + band - skew, h)
                    lineTo(cx - band - skew, h)
                    close()
                }
            clipPath(front) {
                drawPath(
                    bandPath,
                    brush =
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (dark) .13f else .17f),
                                Color.White.copy(alpha = if (dark) .44f else .52f),
                                Color.White.copy(alpha = if (dark) .13f else .17f),
                                Color.Transparent,
                            ),
                            startX = cx - band - skew,
                            endX = cx + band,
                        ),
                )
            }
        }
        if (charging) {
            val count = 12
            for (i in 0 until count) {
                val seed = (i * .618034f) % 1f
                val bx = w * (.10f + seed * .80f)
                val localSurface = height(bx, 1.65f, -1f, amp * .55f, .82f)
                val cycle = ((p * (1.5f + (i % 3) * .22f)) + i * .173f) % 1f
                val bottom = h - 2.dp.toPx()
                val by = bottom - cycle * (bottom - localSurface)
                if (by > localSurface + 1.dp.toPx()) {
                    val r = (1.4f + (i % 4) * .6f).dp.toPx()
                    val fade = (1f - cycle * .75f).coerceIn(0f, 1f)
                    drawCircle(
                        Color.White.copy(alpha = (if (dark) .42f else .36f) * fade),
                        r,
                        Offset(bx + kotlin.math.sin(cycle * tau + i) * 2.dp.toPx(), by),
                    )
                    drawCircle(color.copy(alpha = .55f * fade), r * .42f, Offset(bx, by))
                }
            }
        }
    }
}

@Composable
private fun BatteryStatusPill(
    text: String,
    color: Color,
    dark: Boolean,
    charging: Boolean,
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    val pulse =
        if (charging)
            rememberInfiniteTransition(label = "chargePill").animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(1000, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "chargePillPulse",
            )
        else null
    Row(
        modifier
            .graphicsLayer {
                pulse?.let {
                    val p = it.value.coerceIn(0f, 1f)
                    scaleX = 1f + .04f * p
                    scaleY = 1f + .04f * p
                    alpha = .78f + .22f * p
                }
            }
            .clip(CircleShape)
            .background(color.copy(alpha = if (dark) .20f else .14f))
            .border(1.dp, color.copy(alpha = if (dark) .32f else .24f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        BatteryGlyph(color, charging, fraction, Modifier.size(width = 17.dp, height = 10.dp))
        MiText(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color)
    }
}

@Composable
private fun BatteryGlyph(
    color: Color,
    charging: Boolean,
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.1.dp.toPx()
        val bodyW = w * .84f
        val bodyTop = h * .12f
        val bodyH = h * .76f
        val cr = bodyH * .30f
        val outline = color.copy(alpha = .78f)
        drawRoundRect(
            color = outline,
            topLeft = Offset(0f, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(cr, cr),
            style = Stroke(stroke),
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(bodyW + stroke * .7f, h * .34f),
            size = Size(w * .09f, h * .32f),
            cornerRadius = CornerRadius(stroke, stroke),
        )
        val inset = stroke * 1.7f
        val innerH = (bodyH - inset * 2f).coerceAtLeast(0f)
        val innerW = (bodyW - inset * 2f).coerceAtLeast(0f)
        val fillW = innerW * fraction.coerceIn(0f, 1f)
        if (fillW > 0f) {
            drawRoundRect(
                brush =
                    Brush.verticalGradient(
                        listOf(lerp(color, Color.White, .30f), color),
                        startY = bodyTop + inset,
                        endY = bodyTop + bodyH - inset,
                    ),
                topLeft = Offset(inset, bodyTop + inset),
                size = Size(fillW, innerH),
                cornerRadius = CornerRadius(cr * .55f, cr * .55f),
            )
        }
        if (charging) {
            val cx = bodyW * .5f
            val cy = h * .5f
            val bh = bodyH * .62f
            val bw = bodyW * .34f
            val bolt =
                Path().apply {
                    moveTo(cx + bw * .10f, cy - bh * .50f)
                    lineTo(cx - bw * .42f, cy + bh * .06f)
                    lineTo(cx - bw * .04f, cy + bh * .06f)
                    lineTo(cx - bw * .14f, cy + bh * .50f)
                    lineTo(cx + bw * .42f, cy - bh * .08f)
                    lineTo(cx + bw * .04f, cy - bh * .08f)
                    close()
                }
            drawPath(bolt, Color.White.copy(alpha = .95f))
        }
    }
}

@Composable
internal fun MiHome(vm: Dashboard, temp: IntState, level: IntState, charging: State<Boolean>) {
    val c = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val pct = level.intValue
    val chargingNow by charging
    val chargingActive = chargingNow && pct in 0 until 100
    val tilt = rememberTilt()
    val running = vm.linked && vm.service == "running"
    val enabled = !vm.modeBlocked && vm.linked && !vm.conflict
    val neutral = c.onSurfaceVariantSummary
    val status =
        when {
            !vm.linked -> if (vm.busy) "正在连接" else "未连接 Root"
            running -> "服务运行中"
            else -> "服务未运行"
        }
    val tone =
        when {
            !vm.linked -> neutral
            !running -> c.error
            vm.monet -> c.primary
            dark -> Color(0xFF63DBB2)
            else -> Color(0xFF087659)
        }
    val targetWaveColor = HomeStyles.batteryColor(pct, dark)?.let { Color(it) } ?: tone
    val waveColor by
        androidx.compose.animation.animateColorAsState(
            targetValue = targetWaveColor,
            animationSpec = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            label = "batteryWaveColor",
        )
    val icons = remember {
        listOf(
            MiuixIcons.Symbol.CoolingFan.toImageVector(weight = 620f),
            MiuixIcons.Symbol.Tune.toImageVector(weight = 620f),
            MiuixIcons.Symbol.SpeedConversion.toImageVector(weight = 620f),
            MiuixIcons.Symbol.Rocket.toImageVector(weight = 620f),
        )
    }
    val kernel = remember {
        System.getProperty("os.version")?.substringBefore('-')?.takeIf { it.isNotBlank() } ?: "—"
    }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(top = 6.dp + LocalTopSpace.current, bottom = 16.dp + LocalDockSpace.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = MiCorners.hero,
            insideMargin = PaddingValues(0.dp),
            colors =
                MiCards.defaultColors(
                    color =
                        lerp(
                            c.surfaceContainer,
                            waveColor,
                            (if (dark) .13f else .09f) + if (chargingActive) .05f else 0f,
                        )
                ),
        ) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(MiCorners.hero))) {
                BatteryWater(
                    pct,
                    waveColor,
                    dark,
                    chargingActive,
                    tilt,
                    Modifier.matchParentSize(),
                )
                Canvas(Modifier.matchParentSize()) {
                    drawRect(
                        brush =
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (dark) .06f else .20f),
                                .55f to Color.Transparent,
                            )
                    )
                }
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                    MiIcon(
                        remember {
                            MiuixIcons.Symbol.TemperatureConversion.toImageVector(weight = 620f)
                        },
                        null,
                        Modifier.offset(x = 14.dp, y = 10.dp).size(118.dp).graphicsLayer {
                            rotationZ = 12f
                            val t = tilt.value
                            translationX = -t.x * 14.dp.toPx()
                            translationY = t.y * 12.dp.toPx()
                        },
                        tint = waveColor.copy(alpha = .16f),
                    )
                }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(tone.copy(alpha = if (dark) .16f else .11f))
                                .border(
                                    1.dp,
                                    tone.copy(alpha = if (dark) .30f else .22f),
                                    CircleShape,
                                )
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(6.dp).background(tone, CircleShape))
                            MiText(
                                status,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = tone,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        BatteryStatusPill(
                            text =
                                when {
                                    pct < 0 -> "电量 —"
                                    chargingNow && pct >= 100 -> "已充满 100%"
                                    chargingNow -> "充电中 $pct%"
                                    else -> "电量 $pct%"
                                },
                            color = waveColor,
                            dark = dark,
                            charging = chargingActive,
                            fraction = if (pct < 0) 0f else pct.coerceIn(0, 100) / 100f,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BatteryReading(temp)
                        MiText("电池温度", fontSize = 13.sp, color = c.onSurfaceVariantSummary)
                    }
                    if (vm.conflict || !vm.linked) {
                        MiText(
                            if (vm.conflict) "原模块管理中 · 只读" else "请检查超级用户授权",
                            fontSize = 14.sp,
                            color = c.onSurface,
                        )
                    } else {
                        val modeAccent =
                            HomeStyles.modeAccent(vm.mode, dark)?.let { Color(it) }
                        val chipColor = modeAccent ?: c.onSurfaceVariantSummary
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiText("当前模式", fontSize = 13.sp, color = c.onSurfaceVariantSummary)
                            Row(
                                Modifier
                                    .clip(CircleShape)
                                    .background(chipColor.copy(alpha = if (dark) .18f else .13f))
                                    .border(
                                        1.dp,
                                        chipColor.copy(alpha = if (dark) .38f else .26f),
                                        CircleShape,
                                    )
                                    .padding(horizontal = 9.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(6.dp).background(chipColor, CircleShape))
                                MiText(
                                    modeNames[vm.mode] ?: "未识别",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = chipColor,
                                )
                            }
                            val tail =
                                listOf(
                                        if (vm.edited) "已编辑" else "",
                                        vm.cooldownText.removePrefix(" · ").trim(),
                                    )
                                    .filter { it.isNotEmpty() }
                                    .joinToString(" · ")
                            if (tail.isNotEmpty())
                                MiText(tail, fontSize = 13.sp, color = c.onSurfaceVariantSummary)
                        }
                    }
                }
                Box(
                    Modifier.matchParentSize()
                        .border(
                            1.dp,
                            waveColor.copy(alpha = if (dark) .30f else .24f),
                            RoundedCornerShape(MiCorners.hero),
                        )
                )
            }
        }
        TemplateUpdateButton(vm)
        for (row in 0..1) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (index in row * 2..row * 2 + 1) ModeTile(
                vm,
                index,
                icons[index],
                enabled,
                Modifier.weight(1f),
            )
        }
        MiSection {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                DeviceValue(
                    remember { MiuixIcons.Symbol.MyDevice.toImageVector(weight = 620f) },
                    "设备型号",
                    vm.marketName,
                )
                DeviceValue(
                    remember { MiuixIcons.Symbol.Tags.toImageVector(weight = 620f) },
                    "安卓版本",
                    "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
                )
                DeviceValue(
                    remember { MiuixIcons.Symbol.SystemUpdate.toImageVector(weight = 620f) },
                    "系统版本",
                    vm.osVersion,
                )
                DeviceValue(
                    remember { MiuixIcons.Symbol.Processor.toImageVector(weight = 620f) },
                    "内核版本",
                    kernel,
                )
                DeviceValue(
                    remember { MiuixIcons.Symbol.Lock.toImageVector(weight = 620f) },
                    "配置保护",
                    when {
                        !vm.linked -> "未检测"
                        vm.locked -> "已锁定"
                        else -> "未锁定"
                    },
                )
            }
        }
        MiSection {
            MiRow(
                enabled = enabled && vm.needsRestore,
                onClick = { vm.apply("official") },
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                startAction = {
                    MiIcon(
                        remember {
                            MiuixIcons.Symbol.PhoneBackupRestore.toImageVector(weight = 620f)
                        },
                        null,
                        Modifier.padding(end = 10.dp).size(20.dp),
                        tint = c.primary,
                    )
                },
                endActions = { MiNext() },
            ) {
                MiText(
                    when {
                        vm.switchingTo == "official" -> "正在恢复…"
                        vm.linked && !vm.needsRestore -> "已使用官方温控"
                        else -> "恢复官方温控"
                    },
                    color = c.onSurface,
                    fontSize = 16.sp,
                )
            }
            MiRow(
                enabled = enabled && (vm.mode != "factory" || vm.edited),
                onClick = { vm.apply("factory") },
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                startAction = {
                    MiIcon(
                        remember { MiuixIcons.Symbol.Layers.toImageVector(weight = 620f) },
                        null,
                        Modifier.padding(end = 10.dp).size(20.dp),
                        tint = c.primary,
                    )
                },
                endActions = { MiNext() },
            ) {
                MiText(vm.factoryActionLabel(), color = c.onSurface, fontSize = 16.sp)
            }
            MiRow(
                enabled = enabled,
                onClick = {
                    vm.work {
                        val result = vm.api.call("removeChargeControl") as org.json.JSONObject
                        val sections = result.optInt("sections", 0)
                        vm.refresh()
                        vm.message = if (sections == 0) "没有找到 MONITOR-BAT 或 SIC-BAT，无需修改" else "已移除 $sections 个充电调控段"
                    }
                },
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                startAction = {
                    MiIcon(
                        remember { MiuixIcons.Symbol.TemperatureConversion.toImageVector(weight = 620f) },
                        null,
                        Modifier.padding(end = 10.dp).size(20.dp),
                        tint = c.primary,
                    )
                },
                endActions = { MiNext() },
            ) {
                MiText("去除充电调控", color = c.onSurface, fontSize = 16.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.(finish: (() -> Unit) -> Unit) -> Unit,
) {
    // Keep the host composed until its native exit completes. The first action wins.
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var finished by remember { mutableStateOf(false) }
    fun complete() {
        if (finished) return
        finished = true
        (pending ?: onDismissRequest).invoke()
    }
    if (LocalMi.current) {
        fun finish(action: () -> Unit) {
            if (pending == null) pending = action
        }
        WindowBottomSheet(
            cornerRadius = MiCorners.sheet,
            show = pending == null,
            onDismissRequest = { finish(onDismissRequest) },
            onDismissFinished = ::complete,
            insideMargin = DpSize(0.dp, 12.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurface) {
                Column(Modifier.fillMaxWidth()) { content(::finish) }
            }
        }
    } else {
        val state = expandedSheetState()
        val scope = rememberCoroutineScope()
        fun finish(action: () -> Unit) {
            if (pending != null || finished) return
            pending = action
            scope.launch {
                try {
                    state.hide()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    pending = null
                    throw e
                }
                if (!state.isVisible) complete() else pending = null
            }
        }
        ModalBottomSheet(onDismissRequest = ::complete, sheetState = state) {
            content(::finish)
        }
    }
}

private val LocalButtonWidth = compositionLocalOf<Modifier> { Modifier }

private val LocalDialogFinish = compositionLocalOf<(() -> Unit) -> Unit> { { action -> action() } }

@Composable
internal fun DialogConfirm(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val finish = LocalDialogFinish.current
    if (LocalMi.current)
        top.yukonga.miuix.kmp.basic.Button(
            cornerRadius = MiCorners.action,
            onClick = { finish(onClick) },
            modifier = LocalButtonWidth.current,
            colors =
                MiButtons.buttonColorsPrimary(
                    color = miFilledBackground(),
                    contentColor = Color.White,
                ),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                this@Button.content()
            }
        }
    else Button(onClick = { finish(onClick) }, content = content)
}

@Composable
internal fun DialogCancel(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val finish = LocalDialogFinish.current
    if (LocalMi.current)
        top.yukonga.miuix.kmp.basic.Button(
            cornerRadius = MiCorners.action,
            onClick = { finish(onClick) },
            modifier = LocalButtonWidth.current,
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurface) {
                this@Button.content()
            }
        }
    else TextButton(onClick = { finish(onClick) }, content = content)
}

@Composable
internal fun AppDialog(
    onDismissRequest: (() -> Unit)?,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    var action by remember { mutableStateOf<(() -> Unit)?>(null) }
    var completed by remember { mutableStateOf(false) }
    val finish: (() -> Unit) -> Unit = { if (action == null) action = it }
    val dismiss: () -> Unit = { onDismissRequest?.let(finish) }
    fun complete() {
        val callback = action ?: return
        if (!completed) {
            completed = true
            callback()
        }
    }
    CompositionLocalProvider(LocalDialogFinish provides finish) {
        if (!LocalMi.current) {
            val visibility = remember { MutableTransitionState(false) }
            visibility.targetState = action == null
            LaunchedEffect(visibility.isIdle, visibility.currentState, action) {
                if (visibility.isIdle && !visibility.currentState) complete()
            }
            Dialog(onDismissRequest = dismiss) {
                AnimatedVisibility(
                    visibleState = visibility,
                    enter = fadeIn(tween(180)) + scaleIn(tween(230), initialScale = .9f),
                    exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = .92f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (title != null) ProvideTextStyle(MaterialTheme.typography.headlineSmall, title)
                            if (text != null) Box(Modifier.weight(1f, fill = false)) {
                                ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                            }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                dismissButton?.invoke()
                                confirmButton()
                            }
                        }
                    }
                }
            }
            return@CompositionLocalProvider
        }
        WindowDialog(
            show = action == null,
            cornerRadius = MiCorners.dialog,
            onDismissRequest = dismiss,
            onDismissFinished = ::complete,
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (title != null)
                    ProvideTextStyle(
                        MiuixTheme.textStyles.title3.copy(color = MiuixTheme.colorScheme.onSurface)
                    ) {
                        title()
                    }
                if (text != null)
                    Box(Modifier.weight(1f, fill = false)) {
                        ProvideTextStyle(
                            MiuixTheme.textStyles.body1.copy(color = MiuixTheme.colorScheme.onSurface)
                        ) {
                            text()
                        }
                    }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompositionLocalProvider(LocalButtonWidth provides Modifier.weight(1f)) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiNext() {
    MiIcon(
        remember { MiuixIcons.Symbol.Next.toImageVector(weight = 620f) },
        "切换",
        Modifier.size(18.dp),
        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
    )
}

@Composable
internal fun MiOption(label: String, active: Boolean, pick: () -> Unit) {
    MiRow(
        onClick = pick,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        endActions = { MiRadio(active, null) },
    ) {
        MiText(
            label,
            fontSize = 16.sp,
            color = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun MiPopup(
    expanded: Boolean,
    names: List<String>,
    end: Boolean,
    dismiss: () -> Unit,
    select: (Int) -> Unit,
) {
    top.yukonga.miuix.kmp.window.WindowListPopup(
        show = expanded,
        alignment =
            if (end) top.yukonga.miuix.kmp.basic.PopupPositionProvider.Align.End
            else top.yukonga.miuix.kmp.basic.PopupPositionProvider.Align.Start,
        maxHeight = 280.dp,
        onDismissRequest = dismiss,
    ) {
        top.yukonga.miuix.kmp.basic.ListPopupColumn {
            if (names.isEmpty()) MiText("暂无区域", Modifier.padding(16.dp))
            names.forEachIndexed { i, name ->
                top.yukonga.miuix.kmp.basic.DropdownImpl(
                    item = top.yukonga.miuix.kmp.basic.DropdownItem(text = name),
                    optionSize = names.size,
                    isSelected = false,
                    index = i,
                ) {
                    select(i)
                }
            }
        }
    }
}

@Composable
internal fun AppScaffold(
    snackbarHost: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    if (LocalMi.current)
        top.yukonga.miuix.kmp.basic.Scaffold(
            snackbarHost = snackbarHost,
            bottomBar = bottomBar,
            content = content,
        )
    else Scaffold(snackbarHost = snackbarHost, bottomBar = bottomBar, content = content)
}
