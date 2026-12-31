package com.t0x5.thermal

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon as MiIcon
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

@Composable
internal fun dockNavBottom(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
internal fun dockGap(navBottom: Dp = dockNavBottom(), floating: Boolean = true): Dp =
    DockMetrics.dockBottomMargin(navBottom.value, floating).dp

internal val LocalDockSpace = compositionLocalOf { 0.dp }
internal val LocalTopSpace = compositionLocalOf { 0.dp }
internal val glassAvailable
    get() = Build.VERSION.SDK_INT >= 33 && isRuntimeShaderSupported()

private const val REFRACTION =
    """
uniform shader scene;
uniform float2 extent;
uniform float2 origin;
uniform float2 optics;
uniform float depth;
half4 main(float2 xy) {
    float2 p=xy-origin-extent*0.5;
    float radius=min(extent.x,extent.y)*0.5;
    float2 delta=p-clamp(p,-extent*0.5+radius,extent*0.5-radius);
    float d=length(delta);
    if (radius-d >= optics.x) return scene.eval(xy);
    float edge=clamp(1.0-(radius-d)/max(optics.x,0.001),0.0,1.0);
    float2 normal=delta/max(d,0.001);
    if (depth>0.5) { normal+=p/max(length(p),0.001); normal/=max(length(normal),0.001); }
    float bend=(1.0-sqrt(max(0.0,1.0-edge*edge)))*optics.y;
    half4 src=scene.eval(xy-normal*bend);
    float shine=edge*edge*edge*(0.05+0.21*max(0.0,dot(normal,float2(-0.6,-0.8))));
    return half4(mix(src.rgb,half3(src.a),half(shine)),src.a);
}
"""

@OptIn(top.yukonga.miuix.kmp.material.internal.InternalGraphicsResourceApi::class)
private fun BackdropEffectScope.refract(lens: Boolean) {
    if (lens) downscaleFactor = if (density >= 2f) 2f else 1f
    val scale = downscaleFactor.coerceAtLeast(1f)
    val inset = backdropTextureOrigin
    val w = size.width / scale
    val h = size.height / scale
    val u = density / scale
    runtimeShaderEffect(if (lens) "EclipseLens" else "EclipseBar", REFRACTION, "scene") {
        setFloatUniform("extent", w, h)
        setFloatUniform("origin", inset.x, inset.y)
        setFloatUniform("optics", (if (lens) 10f else 24f) * u, (if (lens) 14f else 24f) * u)
        setFloatUniform("depth", if (lens) 1f else 0f)
    }
}

private class DockFrame(motion: DockMotion) {
    var runner: Job? = null

    var press by mutableFloatStateOf(motion.press.value)
        private set

    var lensVisible by mutableStateOf(motion.press.value > .001f)
        private set

    var shift by mutableFloatStateOf(motion.shift.value)
        private set

    var geometry by mutableIntStateOf(0)
        private set

    private var center = motion.center.value
    private var horizontal = motion.horizontal.value
    private var vertical = motion.vertical.value
    private var speed = motion.speed.value
    private var rect = motion.useRectClip

    fun publish(motion: DockMotion) {
        press = motion.press.value
        lensVisible = motion.press.value > .001f
        shift = motion.shift.value
        if (
            center == motion.center.value &&
                horizontal == motion.horizontal.value &&
                vertical == motion.vertical.value &&
                speed == motion.speed.value &&
                rect == motion.useRectClip
        )
            return
        center = motion.center.value
        horizontal = motion.horizontal.value
        vertical = motion.vertical.value
        speed = motion.speed.value
        rect = motion.useRectClip
        geometry++
    }
}

private class DockClip {
    private val path = Path()
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var lastWidth = Float.NaN
    private var lastRadius = Float.NaN

    fun outline(x: Float, y: Float, width: Float, radius: Float): Path {
        if (x != lastX || y != lastY || width != lastWidth || radius != lastRadius) {
            path.rewind()
            path.addRoundRect(
                RoundRect(
                    x - width / 2,
                    y - radius,
                    x + width / 2,
                    y + radius,
                    CornerRadius(radius),
                )
            )
            lastX = x
            lastY = y
            lastWidth = width
            lastRadius = radius
        }
        return path
    }
}

@Composable
internal fun Dock(
    vm: Dashboard,
    backdrop: LayerBackdrop?,
    page: Int,
    titles: List<String>,
    preview: Boolean = false,
    select: (Int) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val floating = vm.floating
    val liquid = vm.glass && floating && backdrop != null
    val shape = if (floating) CircleShape else RectangleShape
    val dark = isSystemInDarkTheme()
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val latestPage by rememberUpdatedState(page)
    val latestSelect by rememberUpdatedState(select)
    val motion = remember(titles.size) { DockMotion(page, titles.size) }
    val scope = key(motion) { rememberCoroutineScope() }
    val scale = scope.coroutineContext[androidx.compose.ui.MotionDurationScale]
    val visual = remember(motion) { DockFrame(motion) }
    val tint =
        c.surfaceContainer.copy(
            alpha =
                when {
                    backdrop == null -> 1f
                    liquid -> if (dark) .48f else .40f
                    else -> .80f
                }
        )
    val navBottom = if (preview) 0.dp else dockNavBottom()
    val bottom = if (preview) 0.dp else dockGap(navBottom)
    val frame =
        if (floating)
            Modifier.padding(horizontal = if (preview) 12.dp else 28.dp)
                .padding(bottom = bottom)
                .widthIn(max = 76.dp * titles.size + 8.dp)
                .shadow(
                    9.dp,
                    shape,
                    clip = false,
                    ambientColor = Color.Black.copy(.24f),
                    spotColor = Color.Black.copy(.24f),
                )
        else Modifier
    val glass =
        if (backdrop == null) Modifier.background(tint, shape)
        else
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    blur(if (liquid) 4.dp.toPx() else 12.dp.toPx())
                    noiseCoefficient = 0f
                    if (liquid) refract(false)
                },
                onDrawSurface = { drawRect(tint) },
            )
    val edge =
        if (liquid)
            Modifier.border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(if (dark) .32f else .76f),
                        Color.White.copy(.035f),
                        Color.White.copy(if (dark) .15f else .34f),
                    )
                ),
                shape,
            )
        else Modifier
    val mi = LocalMi.current
    val icons = if (mi) miSymbols() else emptyList()
    fun wake() {
        if (visual.runner?.isActive == true) return
        visual.runner =
            scope.launch {
                var previous = 0L
                do {
                    val now = withFrameNanos { it }
                    val seconds =
                        if (previous == 0L) 1f / 120f
                        else ((now - previous) / 1e9f).coerceIn(.001f, .06f)
                    previous = now
                    val factor = scale?.scaleFactor ?: 1f
                    val more = motion.tick(if (factor == 0f) 1f else seconds / factor)
                    visual.publish(motion)
                } while (more)
            }
    }
    LaunchedEffect(motion, page) {
        if (!motion.held && motion.target != page.toFloat()) {
            motion.settle(page)
            wake()
        }
    }
    val gesture =
        if (!floating) Modifier
        else
            Modifier.pointerInput(motion, rtl) {
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        if (currentEvent.changes.size != 1) {
                            currentEvent.changes.forEach { it.consume() }
                            return@awaitEachGesture
                        }
                        val slot = size.width.coerceAtLeast(1).toFloat() / motion.count
                        val index = (down.position.x / slot).toInt().coerceIn(0, titles.lastIndex)
                        val sign = if (rtl) -1f else 1f
                        motion.down(if (rtl) titles.lastIndex - index else index)
                        wake()
                        var active = false
                        var commit = false
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val change = e.changes.singleOrNull()
                            if (change == null || change.id != down.id) {
                                e.changes.forEach { it.consume() }
                                break
                            }
                            if (change.isConsumed) break
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (
                                !active &&
                                    abs(dy) > viewConfiguration.touchSlop &&
                                    abs(dy) > abs(dx)
                            ) {
                                change.consume()
                                break
                            }
                            if (
                                !active &&
                                    abs(dx) > viewConfiguration.touchSlop * .55f &&
                                    abs(dx) > abs(dy)
                            )
                                active = true
                            if (active) change.consume()
                            else if (change.pressed) {
                                awaitPointerEvent(PointerEventPass.Final)
                                if (change.isConsumed) break
                            }
                            val end = size.width.toFloat()
                            val delta =
                                change.position.x.coerceIn(0f, end) -
                                    change.previousPosition.x.coerceIn(0f, end)
                            if (delta != 0f) {
                                motion.dragBy(delta * sign / slot)
                                wake()
                            }
                            if (!change.pressed) {
                                commit = active
                                break
                            }
                        }
                        val dest = motion.target.roundToInt().coerceIn(0, titles.lastIndex)
                        motion.settle(latestPage)
                        wake()
                        if (commit && dest != latestPage) latestSelect(dest)
                    }
                } finally {
                    if (motion.held) {
                        motion.settle(latestPage)
                        wake()
                    }
                }
            }
    val idle =
        if (backdrop != null) (if (dark) Color.White else Color.Black).copy(.1f)
        else c.primary.copy(.15f)
    val lens = remember { DockClip() }
    val accentInk = c.primary
    val normalInk = if (mi) miInk() else c.onSurface
    val lensRim =
        remember(dark) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(if (dark) .48f else .94f),
                    Color.White.copy(.10f),
                    Color.White.copy(.52f),
                )
            )
        }
    Box(frame.fillMaxWidth().height(if (floating) 64.dp else 68.dp + navBottom)) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    val s =
                        1f +
                            visual.press * (if (liquid) 16.dp else 5.dp).toPx() /
                                size.width.coerceAtLeast(1f)
                    scaleX = s
                    scaleY = s
                    translationX = 4.dp.toPx() * visual.shift * if (rtl) -1f else 1f
                }
                .then(glass)
                .then(edge)
                .clip(shape)
        )
        Box(
            Modifier.fillMaxSize()
                .then(if (floating) Modifier else Modifier.padding(bottom = navBottom))
                .padding(4.dp)
                .then(gesture)
        ) {
            Box(
                Modifier.matchParentSize().graphicsLayer {
                    translationX = 4.dp.toPx() * visual.shift * if (rtl) -1f else 1f
                }
            ) {
                if (liquid) {
                    Box(
                        Modifier.fillMaxHeight()
                            .fillMaxWidth(1f / titles.size)
                            .align(Alignment.CenterStart)
                            .graphicsLayer {
                                visual.geometry
                                val offset =
                                    motion.center.value.coerceIn(0f, titles.lastIndex.toFloat())
                                translationX = offset * size.width * if (rtl) -1f else 1f
                                scaleX = motion.lensWidth(true)
                                scaleY = motion.lensHeight(true)
                                alpha = visual.press.coerceIn(0f, 1f)
                                this.shape = CircleShape
                                shadowElevation = 8.dp.toPx() * alpha
                            }
                            .drawWithContent {
                                if (visual.lensVisible) {
                                    visual.geometry
                                    visual.shift
                                    drawContent()
                                }
                            }
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { CircleShape },
                                effects = { refract(true) },
                                onDrawSurface = {
                                    drawRect(tint)
                                    drawRect(accentInk.copy(.045f))
                                },
                            )
                            .border(.85.dp, lensRim, CircleShape)
                    )
                }
                Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                    val p = if (liquid) visual.press.coerceIn(0f, 1f) else 0f
                    if (p == 1f) return@Canvas
                    visual.geometry
                    val w = size.width / titles.size * motion.lensWidth(liquid)
                    val h = size.height * motion.lensHeight(liquid)
                    val origin =
                        Offset(size.width * motion.fraction(rtl) - w / 2, (size.height - h) / 2)
                    drawRoundRect(
                        idle.copy(alpha = idle.alpha * if (liquid) 1f - p else 1f),
                        origin,
                        Size(w, h),
                        CornerRadius(h / 2),
                    )
                }
                @Composable
                fun tabs(accent: Boolean) {
                    val color = if (accent) accentInk else normalInk
                    Row(
                        Modifier.fillMaxSize()
                            .then(
                                if (accent) Modifier.clearAndSetSemantics {}
                                else Modifier.selectableGroup()
                            )
                            .drawWithContent {
                                visual.geometry
                                val width = size.width / titles.size * motion.lensWidth(liquid)
                                val x = size.width * motion.fraction(rtl)
                                if (motion.useRectClip) {
                                    clipRect(
                                        left = x - width / 2,
                                        right = x + width / 2,
                                        clipOp = if (accent) ClipOp.Intersect else ClipOp.Difference,
                                    ) {
                                        this@drawWithContent.drawContent()
                                    }
                                    return@drawWithContent
                                }
                                val halfH = size.height * motion.lensHeight(liquid) / 2
                                clipPath(
                                    lens.outline(x, size.height / 2, width, halfH),
                                    if (accent) ClipOp.Intersect else ClipOp.Difference,
                                ) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    ) {
                        titles.forEachIndexed { i, name ->
                            val touch =
                                if (accent) Modifier
                                else
                                    Modifier.selectable(
                                        page == i,
                                        role = Role.Tab,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { if (i != latestPage) latestSelect(i) },
                                    )
                            Column(
                                Modifier.weight(1f).fillMaxHeight().then(touch).graphicsLayer {
                                    if (accent) {
                                        val s = 1f + visual.press * if (liquid) .20f else .055f
                                        scaleX = s
                                        scaleY = s
                                    }
                                },
                                verticalArrangement =
                                    Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CompositionLocalProvider(LocalContentColor provides color) {
                                    if (mi)
                                        MiIcon(icons[i], null, Modifier.size(24.dp), tint = color)
                                    else Mark(i)
                                    Text(
                                        name,
                                        color = color,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
                tabs(false)
                tabs(true)
            }
        }
    }
}
