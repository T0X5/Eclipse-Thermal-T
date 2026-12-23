package com.eclipse.thermal

import android.os.Build
import androidx.compose.animation.*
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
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
    if (behavior != null) {
        top.yukonga.miuix.kmp.basic.TopAppBar(
            title = title,
            scrollBehavior = behavior,
            defaultWindowInsetsPadding = false,
            actions = { controls() },
        )
        return
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 3.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(end = 14.dp).heightIn(min = 44.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            controls()
        }
        androidx.compose.animation.Crossfade(
            targetState = title,
            animationSpec = androidx.compose.animation.core.tween(155),
            label = "miTitle",
        ) { name ->
            MiText(
                name,
                Modifier.fillMaxWidth().padding(start = 26.dp, end = 20.dp, top = 4.dp),
                fontSize = 33.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Normal,
                color = c.onSurface,
            )
        }
    }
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
    val selected = vm.linked && vm.mode == id
    val pending = vm.switchingTo == id
    val color by
        androidx.compose.animation.animateColorAsState(
            if (selected) c.tertiaryContainer else c.surfaceContainer,
            animationSpec = androidx.compose.animation.core.tween(175),
            label = "modeColor",
        )
    val tint = if (selected) c.primary else c.onSurface
    MiCard(
        modifier = modifier.semantics { this.selected = selected },
        cornerRadius = MiCorners.tile,
        insideMargin = PaddingValues(0.dp),
        colors = MiCards.defaultColors(color = color, contentColor = tint),
        pressFeedbackType = if (enabled) PressFeedbackType.Sink else PressFeedbackType.None,
        showIndication = enabled,
        onClick = if (enabled) ({ vm.apply(id) }) else null,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MiIcon(
                    icon,
                    null,
                    Modifier.size(24.dp),
                    tint = if (selected) c.primary else miInk(),
                )
                Spacer(Modifier.weight(1f))
                if (pending) MiText("切换中", fontSize = 12.sp, color = c.primary)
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
                        MiIcon(
                            remember { MiuixIcons.Symbol.Ok.toImageVector(weight = 620f) },
                            "已选中",
                            Modifier.size(20.dp),
                            tint = c.primary,
                        )
                    }
            }
            MiText(
                name,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
            )
        }
    }
}

@Composable
internal fun MiHome(vm: Dashboard, temp: IntState) {
    val c = MiuixTheme.colorScheme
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
            isSystemInDarkTheme() -> Color(0xFF63DBB2)
            else -> Color(0xFF087659)
        }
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
            .padding(top = 6.dp, bottom = 16.dp + LocalDockSpace.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = MiCorners.hero,
            insideMargin = PaddingValues(0.dp),
            colors =
                MiCards.defaultColors(
                    color =
                        lerp(c.surfaceContainer, tone, if (isSystemInDarkTheme()) .19f else .115f)
                ),
        ) {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                    MiIcon(
                        remember {
                            MiuixIcons.Symbol.TemperatureConversion.toImageVector(weight = 620f)
                        },
                        null,
                        Modifier.offset(x = 14.dp, y = 10.dp).size(118.dp).graphicsLayer {
                            rotationZ = 12f
                        },
                        tint = tone.copy(alpha = .17f),
                    )
                }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(Modifier.size(8.dp).background(tone, CircleShape))
                        MiText(
                            status,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = tone,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BatteryReading(temp)
                        MiText("电池温度", fontSize = 14.sp, color = c.onSurfaceVariantSummary)
                    }
                    MiText(
                        when {
                            vm.conflict -> "原模块管理中 · 只读"
                            !vm.linked -> "请检查超级用户授权"
                            else ->
                                "当前模式   " +
                                    (modeNames[vm.mode] ?: "未识别") +
                                    (if (vm.edited) " · 已编辑" else "") +
                                    vm.cooldownText
                        },
                        fontSize = 14.sp,
                        color = c.onSurface,
                    )
                }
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

@Composable
internal fun MiPerformanceNotice(mode: String?, onAction: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val linked = mode != null
    val name = modeNames[mode]
    val icon = remember { MiuixIcons.Symbol.SpeedConversion.toImageVector(weight = 560f) }
    val dock = LocalDockSpace.current
    Box(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(top = 6.dp, bottom = dock + 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            MiSection {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = 32.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(68.dp).background(c.tertiaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiIcon(icon, null, Modifier.size(36.dp), tint = c.primary)
                    }
                    Spacer(Modifier.height(18.dp))
                    MiText(
                        when {
                            !linked -> "需要 Root 权限"
                            name != null -> "「$name」不支持性能调节"
                            else -> "当前模式不支持性能调节"
                        },
                        color = c.onSurface,
                        fontSize = 19.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    MiText(
                        if (linked) "切换到「夏日限定」或「深度定制」后，即可调节频率和温度阈值。"
                        else "请在 KernelSU 中为「定制温控」授权后重试。",
                        color = c.onSurfaceVariantSummary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    ActionButton(
                        if (linked) "前往温控页" else "重试连接",
                        true,
                        Modifier.widthIn(min = 160.dp).heightIn(min = 46.dp),
                        click = onAction,
                    )
                }
            }
        }
    }
}
