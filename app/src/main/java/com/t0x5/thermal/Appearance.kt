@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.t0x5.thermal

import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiButtons
import top.yukonga.miuix.kmp.basic.NavigationBar as MiNav
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults as MiNavDefaults
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiItem
import top.yukonga.miuix.kmp.basic.TextButton as MiButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miDark
import top.yukonga.miuix.kmp.theme.lightColorScheme as miLight

private val LocalSystemAccent = staticCompositionLocalOf { Color.Unspecified }
internal val LocalMi = staticCompositionLocalOf { false }

@Composable
internal fun EclipseTheme(vm: Dashboard, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val system = LocalConfiguration.current
    val dark =
        when (vm.themeMode) {
            1 -> false
            2 -> true
            else -> isSystemInDarkTheme()
        }
    val originalDensity = LocalDensity.current
    val percent = vm.pageScale
    val scaled =
        remember(originalDensity, percent) {
            Density(originalDensity.density * percent / 100f, originalDensity.fontScale)
        }
    val localConfig =
        remember(system, dark, percent) {
            Configuration(system).apply {
                screenWidthDp = system.screenWidthDp * 100 / percent
                screenHeightDp = system.screenHeightDp * 100 / percent
                smallestScreenWidthDp = system.smallestScreenWidthDp * 100 / percent

                uiMode =
                    (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        if (dark) Configuration.UI_MODE_NIGHT_YES
                        else Configuration.UI_MODE_NIGHT_NO
            }
        }
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view, dark) {
        if (window != null) {
            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= 28) {
                @Suppress("DEPRECATION")
                window.navigationBarDividerColor = android.graphics.Color.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= 29) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        onDispose {}
    }
    val mi = vm.miuix
    val monet = vm.monet
    val systemBase =
        remember(ctx, dark, monet, system) {
            when {
                monet && Build.VERSION.SDK_INT >= 31 ->
                    if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                dark ->
                    darkColorScheme(
                        primary = Color(0xffC1C2FF),
                        onPrimary = Color(0xff21275C),
                        primaryContainer = Color(0xff383F76),
                        onPrimaryContainer = Color(0xffE1E1FF),
                        secondaryContainer = Color(0xff384056),
                        onSecondaryContainer = Color(0xffDFE5FF),
                    )
                else ->
                    lightColorScheme(
                        primary = Color(0xff4B55A5),
                        onPrimary = Color.White,
                        primaryContainer = Color(0xffDFE1FF),
                        onPrimaryContainer = Color(0xff141C54),
                        secondaryContainer = Color(0xffE0E6FA),
                        onSecondaryContainer = Color(0xff26304C),
                    )
            }
        }
    val hue = if (monet) vm.accentHue else -1
    val base = remember(systemBase, hue, dark) { systemBase.withAccent(hue, dark) }
    val palette =
        remember(base, mi, monet, dark) {
            if (!mi) {
                if (dark) base.copy(onSurface = Color.White, onBackground = Color.White) else base
            } else {
                val accent =
                    if (monet) base.primary else if (dark) Color(0xFF72AAFF) else Color(0xFF3478F6)
                val bg = if (dark) Color(0xFF000000) else Color(0xFFF6F6F8)
                val card = if (dark) Color(0xFF1C1C1E) else Color.White
                val inset = if (dark) Color(0xFF303033) else Color(0xFFF1F2F4)
                val ink = if (dark) Color.White else Color(0xFF171719)
                val muted = if (dark) Color(0xFFC2C3CA) else Color(0xFF696B71)
                val soft = lerp(card, accent, if (dark) .19f else .10f)
                base.copy(
                    primary = accent,
                    onPrimary =
                        if (monet) base.onPrimary else if (dark) Color(0xFF071F40) else Color.White,
                    primaryContainer = soft,
                    onPrimaryContainer = accent,
                    secondary = accent,
                    secondaryContainer = soft,
                    onSecondaryContainer = accent,
                    tertiary = if (monet) base.tertiary else accent,
                    tertiaryContainer = soft,
                    onTertiaryContainer = accent,
                    background = bg,
                    onBackground = ink,
                    surface = bg,
                    onSurface = ink,
                    onSurfaceVariant = muted,
                    surfaceVariant = inset,
                    surfaceContainer = card,
                    surfaceContainerLow = card,
                    surfaceContainerHigh = card,
                    surfaceContainerHighest = inset,
                    surfaceContainerLowest = card,
                    outlineVariant = ink.copy(alpha = .12f),
                    surfaceTint = Color.Transparent,
                )
            }
        }
    val miColors =
        remember(dark, palette) {
            (if (dark) miDark() else miLight()).copy(
                primary = palette.primary,
                onPrimary = palette.onPrimary,
                primaryVariant = palette.primary,
                primaryContainer = palette.primary,
                onPrimaryContainer = palette.onPrimary,
                tertiaryContainer = palette.primaryContainer,
                onTertiaryContainer = palette.primary,
                surface = palette.surface,
                onSurface = palette.onSurface,
                surfaceContainer = palette.surfaceContainer,
                onSurfaceContainer = palette.onSurface,
                onSecondaryVariant = palette.onSurface,
                error = palette.error,
                surfaceVariant = palette.surfaceContainer,
                sliderBackground = palette.surfaceContainerHighest,
                onBackgroundVariant = palette.onSurfaceVariant,
                onSurfaceVariantSummary = palette.onSurfaceVariant,
                onSurfaceVariantActions = palette.onSurfaceVariant,
                dividerLine = palette.outlineVariant,
            )
        }
    MaterialExpressiveTheme(
        colorScheme = palette,
        motionScheme = if (mi) MotionScheme.standard() else MotionScheme.expressive(),
    ) {
        CompositionLocalProvider(
            LocalConfiguration provides localConfig,
            LocalDensity provides scaled,
            LocalMi provides mi,
            LocalSystemAccent provides systemBase.primary,
        ) {
            val indication = LocalIndication.current
            val overscroll = LocalOverscrollFactory.current
            MiuixTheme(colors = miColors) {
                CompositionLocalProvider(
                    LocalContentColor provides palette.onSurface,
                    LocalIndication provides if (mi) LocalIndication.current else indication,
                    LocalOverscrollFactory provides
                        if (mi) LocalOverscrollFactory.current else overscroll,
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun miSymbols() = remember {
    listOf(
        MiuixIcons.Symbol.TemperatureConversion.toImageVector(weight = 650f),
        MiuixIcons.Symbol.SpeedConversion.toImageVector(weight = 650f),
        MiuixIcons.Symbol.NotesFill.toImageVector(weight = 650f),
        MiuixIcons.Symbol.Tune.toImageVector(weight = 650f),
    )
}

@Composable
internal fun MiNavigation(
    page: Int,
    titles: List<String>,
    preview: Boolean = false,
    go: (Int) -> Unit,
) {
    val icons = miSymbols()
    val c = MaterialTheme.colorScheme
    val colors =
        MiNavDefaults.navigationBarItemColors(
            unselectedContentColor = c.onSurfaceVariant,
            selectedContentColor = miInk(),
        )
    MiNav(color = c.surface, showDivider = false, defaultWindowInsetsPadding = !preview) {
        titles.forEachIndexed { i, label ->
            MiItem(
                selected = page == i,
                onClick = { go(i) },
                icon = icons[i],
                label = label,
                colors = colors,
            )
        }
    }
}

@Composable
internal fun ActionButton(
    title: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    click: () -> Unit,
) {
    if (LocalMi.current)
        MiButton(
            cornerRadius = MiCorners.action,
            text = title,
            onClick = click,
            enabled = enabled,
            modifier = modifier,
            minWidth = 68.dp,
            minHeight = 40.dp,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            colors = if (primary) miFilledColors() else MiButtons.textButtonColors(),
        )
    else if (primary)
        Button(onClick = click, enabled = enabled, modifier = modifier) { Text(title) }
    else FilledTonalButton(onClick = click, enabled = enabled, modifier = modifier) { Text(title) }
}

@Composable
internal fun ThemeSettings(vm: Dashboard) {
    val c = MaterialTheme.colorScheme
    val mi = LocalMi.current
    val available = Build.VERSION.SDK_INT >= 31
    val note =
        if (!available) "需要 Android 12 或更高版本"
        else if (vm.monet) "动态配色 · ${accentName(vm.accentHue)}"
        else if (mi) "固定配色 · 澎湃蓝" else "固定配色 · 靛蓝"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mi) ToolHeading("界面风格")
        else
            Text(
                "界面风格",
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                color = c.primary,
                fontWeight = FontWeight.SemiBold,
            )
        val body: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (style in listOf(false, true)) {
                        val selected = mi == style
                        val name = if (style) "MIUIX" else "MD3E"
                        val tint =
                            when {
                                vm.monet -> c.primary
                                style ->
                                    if (isSystemInDarkTheme()) Color(0xFF72AAFF)
                                    else Color(0xFF3478F6)
                                else ->
                                    if (isSystemInDarkTheme()) Color(0xffC1C2FF)
                                    else Color(0xFF4B55A5)
                            }
                        Surface(
                            selected = selected,
                            onClick = { if (!selected) vm.setDesign(style) },
                            modifier = Modifier.weight(1f),
                            color = if (selected) c.primaryContainer else c.surfaceContainerHighest,
                            shape = if (mi) MiCorners.insetShape else RoundedCornerShape(18.dp),
                            border = if (selected) BorderStroke(2.dp, c.primary) else null,
                        ) {
                            Column(
                                Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Canvas(Modifier.fillMaxWidth().height(53.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    fun bar(
                                        x: Float,
                                        y: Float,
                                        width: Float,
                                        height: Float,
                                        r: Float,
                                        color: Color,
                                    ) {
                                        drawRoundRect(
                                            color,
                                            androidx.compose.ui.geometry.Offset(x * w, y * h),
                                            androidx.compose.ui.geometry.Size(
                                                width * w,
                                                height * h,
                                            ),
                                            androidx.compose.ui.geometry.CornerRadius(r * h),
                                        )
                                    }
                                    bar(0f, 0f, .41f, .095f, .05f, c.onSurface.copy(alpha = .72f))
                                    if (style) {
                                        for (i in 0..1) {
                                            val y = .21f + i * .41f
                                            bar(0f, y, 1f, .36f, .1f, c.surfaceContainer)
                                            bar(
                                                .08f,
                                                y + .14f,
                                                .4f,
                                                .08f,
                                                .04f,
                                                c.onSurfaceVariant.copy(alpha = .5f),
                                            )
                                            bar(
                                                .73f,
                                                y + .09f,
                                                .2f,
                                                .18f,
                                                .09f,
                                                if (i == 0) tint else c.outlineVariant,
                                            )
                                        }
                                    } else {
                                        bar(0f, .21f, 1f, .39f, .19f, tint)
                                        bar(0f, .67f, .48f, .33f, .11f, tint.copy(alpha = .30f))
                                        bar(.52f, .67f, .48f, .33f, .11f, tint.copy(alpha = .18f))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        name,
                                        Modifier.weight(1f),
                                        color = c.onSurface,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (selected)
                                        Text("✓", color = c.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                ThemeModeRow(vm)
                EffectRow(ToolGlyph.Monet, "Monet 取色", note, vm.monet, available, vm::useMonet)
                Reveal(vm.monet) { AccentPicker(vm, LocalSystemAccent.current) }
            }
        }
        if (mi) MiSection { body() }
        else Surface(shape = RoundedCornerShape(26.dp), color = c.surfaceContainer) { body() }
    }
}

@Composable
internal fun AdaptiveCard(body: @Composable () -> Unit) {
    if (LocalMi.current) MiSection { body() }
    else
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(22.dp),
            content = body,
        )
}

@Composable
internal fun miFilledBackground(): Color {
    val accent = MaterialTheme.colorScheme.primary
    return remember(accent) {
        var bg = accent
        while (bg.luminance() > .182f) bg = lerp(bg, Color.Black, .065f)
        bg
    }
}

@Composable
internal fun miFilledColors() =
    MiButtons.textButtonColorsPrimary(color = miFilledBackground(), textColor = Color.White)

private val themeOptions = listOf("跟随系统", "浅色", "深色")

@Composable
private fun ThemeModeRow(vm: Dashboard) {
    val c = MaterialTheme.colorScheme
    val mi = LocalMi.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 2.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "外观模式",
            Modifier.padding(start = 4.dp),
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
        )
        if (mi)
            top.yukonga.miuix.kmp.basic.TabRowWithContour(
                tabs = themeOptions,
                selectedTabIndex = vm.themeMode,
                onTabSelected = vm::selectThemeMode,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp,
                maxWidth = 600.dp,
                height = 38.dp,
                itemSpacing = 3.dp,
            )
        else
            Row(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                themeOptions.forEachIndexed { index, name ->
                    val chosen = index == vm.themeMode
                    val start = if (index == 0 || chosen) 24.dp else 7.dp
                    val end = if (index == 2 || chosen) 24.dp else 7.dp
                    Box(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(start, end, end, start))
                            .background(if (chosen) c.primary else c.surfaceContainerHighest)
                            .selectable(chosen, role = Role.RadioButton) {
                                vm.selectThemeMode(index)
                            }
                            .heightIn(min = 46.dp)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (chosen) c.onPrimary else c.onSurface,
                        )
                    }
                }
            }
    }
}
