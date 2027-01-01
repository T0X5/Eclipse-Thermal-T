@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.t0x5.thermal

import android.os.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SnackbarDuration as MiDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost as MiSnackHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState as MiSnackState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.nav.core.*
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

internal val modes =
    listOf(
        "cool" to "夏日限定",
        "pro" to "深度定制",
        "extreme" to "极致性能",
        "danger" to "丧心病狂",
        "official" to "官方温控",
    )
internal val modeNames = modes.toMap() + ("factory" to "官方模板")
internal val customModes = modes.filterNot { it.first == "official" }
internal val titles = listOf("温控", "性能", "编辑", "工具")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: Dashboard = viewModel()
            EclipseTheme(vm) { App(vm) }
        }
    }
}

@Composable
internal fun Mark(i: Int) {
    val c = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = Stroke(2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Int, y: Int, a: Int, b: Int) =
            drawLine(c, Offset(x * u, y * u), Offset(a * u, b * u), 2 * u, StrokeCap.Round)
        when (i) {
            0 -> {
                drawCircle(c, 9 * u, style = stroke)
                drawCircle(c, 4 * u)
            }
            1 -> {
                line(5, 19, 5, 13)
                line(12, 19, 12, 4)
                line(19, 19, 19, 9)
            }
            2 -> {
                line(5, 16, 16, 5)
                line(16, 5, 19, 8)
                line(19, 8, 8, 19)
                line(8, 19, 4, 20)
                line(4, 20, 5, 16)
            }
            else -> {
                for (k in 0..2) {
                    val y = 5 + k * 7
                    val x = if (k == 1) 8 else 16
                    line(3, y, x - 3, y)
                    line(x + 3, y, 21, y)
                    drawCircle(c, 2.5f * u, Offset(x * u, y * u), style = stroke)
                }
            }
        }
    }
}

private val pageTitles = listOf("定制温控", "性能调节", "配置编辑", "工具与设置")
private val tabMotion =
    tween<IntOffset>(durationMillis = 310, easing = CubicBezierEasing(.22f, .68f, .18f, 1f))

private enum class Screen : NavKey {
    Main,
    Theme,
    Cooler,
    About,
}

private val screenSaver =
    Saver<NavBackStack, String>(
        save = { (it.last() as Screen).name },
        restore = { name ->
            navBackStackOf(Screen.Main).apply {
                Screen.entries.firstOrNull { it.name == name && it != Screen.Main }?.let { add(it) }
            }
        },
    )

@Composable
private fun App(vm: Dashboard) {
    val stack = rememberSaveable(saver = screenSaver) { navBackStackOf(Screen.Main) }
    fun close() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    val swipe =
        when {
            !vm.swipeBack -> NavSwipeDirection.None
            LocalLayoutDirection.current == LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
            else -> NavSwipeDirection.LeftToRight
        }
    ReleaseDialog(vm.updates)
    NavDisplay(
        backStack = stack,
        modifier = Modifier.fillMaxSize(),
        onBack = ::close,
        effects =
            NavDisplayEffects(
                cornerClipRadius = rememberNavSystemCornerRadius(),
                blockInputDuringTransition = true,
            ),
    ) {
        entry<Screen>(swipeDismiss = swipe) { route ->
            when (route) {
                Screen.Main ->
                    MainPages(vm, stack.size == 1) { next -> if (stack.size == 1) stack.add(next) }
                Screen.Theme ->
                    Box(
                        Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .safeDrawingPadding()
                    ) {
                        ThemePage(vm, ::close)
                    }
                Screen.Cooler ->
                    Box(
                        Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .safeDrawingPadding()
                    ) {
                        CoolerPage(::close)
                    }
                Screen.About -> if (LocalMi.current) AboutPage(vm.updates, ::close) else MaterialAbout(vm.updates, ::close)
            }
            if (route != Screen.Main)
                BackHandler(enabled = !vm.swipeBack && stack.lastOrNull() == route) { close() }
        }
    }
}

@Composable
private fun MainPages(vm: Dashboard, active: Boolean, open: (Screen) -> Unit) {
    val mi = LocalMi.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val h = LocalHapticFeedback.current

    var dirty by remember { mutableStateOf(false) }
    val perfActions = remember { PerformanceActions() }
    val editActions = remember { TextActions() }
    var pendingPage by remember { mutableIntStateOf(-1) }
    val focus = LocalFocusManager.current
    val typing = WindowInsets.isImeVisible

    fun go(next: Int) {
        if (!active || next == page || vm.switchingTo != null || pendingPage >= 0) return
        focus.clearFocus()
        if (dirty) pendingPage = next
        else {
            page = next
        }
    }
    BackHandler(active && page != 0) { go(0) }
    if (active && vm.updates.available == null && vm.updates.upstreamAvailable == null && vm.showTemplateUpdate && vm.linked && !vm.busy && !vm.conflict && !dirty) {
        LaunchedEffect(Unit) { vm.noticeShown() }
        val later = { vm.showTemplateUpdate = false }
        AppDialog(
            onDismissRequest = later,
            title = { Text("本地模板有更新") },
            text = { TemplateUpdateDetails(vm.missingTemplates) },
            dismissButton = { DialogCancel(onClick = later) { Text("稍后再说") } },
            confirmButton = {
                DialogConfirm(onClick = {
                    later()
                    vm.work {
                        vm.generateTemplates()
                        vm.refresh()
                        vm.message = "已更新四套本地模板"
                    }
                }) { Text("重新生成") }
            },
        )
    }
    if (pendingPage >= 0)
        AppDialog(
            onDismissRequest = { pendingPage = -1 },
            title = { Text("放弃未保存的修改？") },
            text = { Text("切换页面会丢失当前草稿。你可以先预览并保存。") },
            confirmButton = {
                DialogCancel(
                    onClick = {
                        dirty = false
                        page = pendingPage
                        pendingPage = -1
                    }
                ) {
                    Text("放弃并离开")
                }
            },
            dismissButton = { DialogConfirm(onClick = { pendingPage = -1 }) { Text("继续编辑") } },
        )
    val toolsPage = page == 3
    val dockVisible = !typing && !(page == 2 && editActions.full)
    val overlay = dockVisible && (vm.floating || vm.blurBar)
    val backdrop =
        if (overlay && vm.blurBar && glassAvailable)
            rememberLayerBackdrop(backgroundColor = MaterialTheme.colorScheme.surface)
        else null
    val navBottom = dockNavBottom()
    val reserve = DockMetrics.reserve(overlay, vm.floating, navBottom.value).dp
    val snackbarReserve = DockMetrics.snackbarReserve(reserve.value, navBottom.value).dp
    AppScaffold(
        snackbarHost = { AppNotice(vm, mi, Modifier.padding(bottom = snackbarReserve)) },
        bottomBar = {
            if (dockVisible && !overlay)
                Box(Modifier) {
                    if (mi)
                        MiNavigation(page, titles) {
                            h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            go(it)
                        }
                    else
                        NavigationBar {
                            titles.forEachIndexed { i, t ->
                                NavigationBarItem(
                                    selected = i == page,
                                    onClick = {
                                        h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        go(i)
                                    },
                                    icon = { Mark(i) },
                                    label = { Text(t) },
                                )
                            }
                        }
                }
        },
    ) { insets ->
        val layoutDir = LocalLayoutDirection.current
        val contentModifier =
            when {
                mi ->
                    Modifier.padding(
                        start = insets.calculateLeftPadding(layoutDir),
                        top = 0.dp,
                        end = insets.calculateRightPadding(layoutDir),
                        bottom = if (overlay) 0.dp else insets.calculateBottomPadding(),
                    )
                overlay ->
                    Modifier.padding(
                        start = insets.calculateLeftPadding(layoutDir),
                        top = insets.calculateTopPadding(),
                        end = insets.calculateRightPadding(layoutDir),
                        bottom = 0.dp,
                    )
                else -> Modifier.padding(insets)
            }
        Box(
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .then(contentModifier)
                .imePadding()
        ) {
            CompositionLocalProvider(LocalDockSpace provides reserve) {
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                AnimatedContent(
                    targetState = page,
                    modifier =
                        Modifier.fillMaxSize()
                            .clipToBounds()
                            .then(
                                if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier
                            ),
                    label = "mainTabs",
                    transitionSpec = {
                        val direction = if ((targetState > initialState) != rtl) 1 else -1
                        val enter = slideInHorizontally(tabMotion) { direction * it }
                        val exit = slideOutHorizontally(tabMotion) { -direction * it }
                        (enter togetherWith exit) using null
                    },
                ) { i ->
                    val behavior = if (mi) MiuixScrollBehavior() else null
                    val save =
                        when (i) {
                            1 -> perfActions.preview
                            2 -> editActions.save
                            else -> null
                        }
                    val undo =
                        when (i) {
                            1 -> perfActions.undo
                            2 -> editActions.undo
                            else -> null
                        }
                    val reload: () -> Unit = {
                        if (i == 2 && editActions.reload != null) editActions.reload?.invoke()
                        else vm.connect()
                    }
                    val showHeader = !typing || i !in 1..2
                    val tabBody: @Composable () -> Unit = {
                        when {
                            i == 0 -> Home(vm)
                            vm.switchingTo != null ->
                                Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("正在切换温控…")
                                }
                            i == 3 ->
                                Tools(
                                    vm,
                                    openTheme = {
                                        focus.clearFocus()
                                        open(Screen.Theme)
                                    },
                                    openAbout = {
                                        focus.clearFocus()
                                        open(Screen.About)
                                    },
                                    openCooler = {
                                        focus.clearFocus()
                                        open(Screen.Cooler)
                                    },
                                )
                            !vm.linked && vm.busy ->
                                Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("正在读取设备配置…")
                                }
                            !vm.linked && i == 1 -> PerformanceNotice(null) { vm.connect() }
                            !vm.linked ->
                                Column(
                                    Modifier.padding(18.dp).padding(top = LocalTopSpace.current)
                                ) {
                                    Block {
                                        Text("请在 KernelSU 中授权「定制温控T」后重试")
                                        Button(onClick = { vm.connect() }, enabled = !vm.busy) {
                                            Text("重试连接")
                                        }
                                    }
                                }
                            i == 1 ->
                                Performance(
                                    vm.mode,
                                    vm.api,
                                    perfActions,
                                    openHome = { go(0) },
                                ) {
                                    if (page == 1) dirty = it
                                }
                            i == 2 && vm.mode == "official" -> OfficialEditor { go(0) }
                            i == 2 ->
                                Editor(vm.mode, vm.api, editActions) {
                                    if (page == 2) dirty = it
                                }
                            else -> Unit
                        }
                    }
                    if (mi) {
                        val topBackdrop =
                            if (vm.blurBar && glassAvailable)
                                rememberLayerBackdrop(
                                    backgroundColor = MaterialTheme.colorScheme.surface
                                )
                            else null
                        val statusTop =
                            WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        Box(Modifier.fillMaxSize().graphicsLayer()) {
                            top.yukonga.miuix.kmp.basic.Scaffold(
                                containerColor = Color.Transparent,
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                topBar = {
                                    if (showHeader)
                                        MiHeader(
                                            behavior,
                                            pageTitles[i],
                                            !vm.busy,
                                            undo,
                                            save,
                                            reload,
                                            topBackdrop,
                                        )
                                },
                            ) { inner ->
                                val barBottom =
                                    if (showHeader) inner.calculateTopPadding() else statusTop
                                CompositionLocalProvider(LocalTopSpace provides barBottom + 3.dp) {
                                    Box(
                                        Modifier.fillMaxSize()
                                            .then(
                                                if (topBackdrop != null)
                                                    Modifier.layerBackdrop(topBackdrop)
                                                else Modifier
                                            )
                                            .then(
                                                if (behavior != null)
                                                    Modifier.nestedScroll(
                                                        behavior.nestedScrollConnection
                                                    )
                                                else Modifier
                                            )
                                            .clipToBounds()
                                    ) {
                                        tabBody()
                                        if (vm.busy)
                                            Box(
                                                Modifier.align(Alignment.TopCenter)
                                                    .fillMaxWidth()
                                                    .padding(top = barBottom)
                                            ) {
                                                top.yukonga.miuix.kmp.basic.LinearProgressIndicator(
                                                    Modifier.fillMaxWidth()
                                                )
                                            }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize().graphicsLayer()) {
                            if (showHeader)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .padding(
                                            start = 22.dp,
                                            end = 13.dp,
                                            top = 20.dp,
                                            bottom = 8.dp,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "ECLIPSE  /  ${Build.DEVICE.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            letterSpacing = 2.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            pageTitles[i],
                                            fontSize = 32.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    if (undo != null)
                                        TextButton(onClick = undo, enabled = !vm.busy) {
                                            Text("撤销")
                                        }
                                    if (save != null) ActionButton("保存", !vm.busy, click = save)
                                    else
                                        ActionButton(
                                            when {
                                                vm.linked -> "刷新"
                                                vm.busy -> "连接中…"
                                                else -> "重试 Root"
                                            },
                                            !vm.busy && !dirty,
                                            primary = false,
                                            click = reload,
                                        )
                                }
                            Box(Modifier.fillMaxWidth().height(3.dp)) {
                                if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                            Box(
                                Modifier.weight(1f)
                                    .fillMaxWidth()
                                    .clipToBounds()
                            ) {
                                tabBody()
                            }
                        }
                    }
                }
            }
            if (overlay)
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Dock(vm, backdrop, page, titles) {
                        h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        go(it)
                    }
                }
        }
    }
}

@Composable
internal fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter =
            expandVertically(
                tween(180, easing = LinearOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(130)),
        exit = shrinkVertically(tween(135), shrinkTowards = Alignment.Top) + fadeOut(tween(85)),
    ) {
        content()
    }
}

@Composable
private fun AppNotice(vm: Dashboard, mi: Boolean, modifier: Modifier) {
    val text = vm.message
    val duration = if (text.startsWith("已切换至")) 1250L else if (text.length <= 12) 1600L else 2800L
    if (mi) {
        val host = remember { MiSnackState() }
        MiSnackHost(host, modifier)
        LaunchedEffect(text) {
            host.newestSnackbarData()?.dismiss()
            if (text.isNotEmpty()) {
                host.showSnackbar(text, duration = MiDuration.Custom(duration))
                if (vm.message == text) vm.message = ""
            }
        }
    } else {
        val host = remember { SnackbarHostState() }
        val access = LocalAccessibilityManager.current
        SnackbarHost(host, modifier)
        LaunchedEffect(text) {
            if (text.isNotEmpty()) {
                val timeout =
                    access?.calculateRecommendedTimeoutMillis(duration, containsText = true)
                        ?: duration
                withTimeoutOrNull(timeout) {
                    host.showSnackbar(text, duration = SnackbarDuration.Indefinite)
                }
                if (vm.message == text) vm.message = ""
            }
        }
    }
}
