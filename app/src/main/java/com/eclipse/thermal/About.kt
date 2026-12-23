// Adapted from KernelSU Manager AboutMiuix.kt at aa2bf79 (GPL-3.0).
package com.eclipse.thermal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import com.eclipse.thermal.effect.BgEffectBackground
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

internal const val projectUrl = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android"
private const val groupNumber = "602395784"

internal fun Context.openProject(path: String = "") {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, (projectUrl + path).toUri())) }
        .onFailure { Toast.makeText(this, "未找到可用浏览器", Toast.LENGTH_SHORT).show() }
}

internal fun Context.openGroup() {
    getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("定制温控 QQ 群", groupNumber))
    val intent =
        Intent(
                Intent.ACTION_VIEW,
                ("mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$groupNumber&card_type=group&source=qrcode")
                    .toUri(),
            )
            .setPackage("com.tencent.mobileqq")
    if (runCatching { startActivity(intent) }.isFailure)
        Toast.makeText(this, "群号已复制，请在 QQ 搜索 $groupNumber", Toast.LENGTH_LONG).show()
}

@Composable
internal fun AboutEntry(open: () -> Unit) {
    val c = MaterialTheme.colorScheme
    if (LocalMi.current)
        MiSection {
            MiRow(
                title = "关于",
                insideMargin = PaddingValues(20.dp, 16.dp),
                startAction = { ToolIcon(ToolGlyph.About) },
                endActions = { MiNext() },
                onClick = open,
            )
        }
    else
        Surface(onClick = open, shape = RoundedCornerShape(26.dp), color = c.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(40.dp)
                        .background(
                            c.primaryContainer,
                            androidx.compose.foundation.shape.CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    ToolIcon(ToolGlyph.About)
                }
                Text(
                    "关于",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                MiNext()
            }
        }
}

@Composable
internal fun AboutPage(updates: AppUpdates, back: () -> Unit) {
    val topAppBarScrollBehavior = MiuixScrollBehavior()
    val lazyListState = rememberLazyListState()
    var logoHeightPx by remember { mutableIntStateOf(0) }

    val scrollProgress =
        remember(lazyListState) {
            derivedStateOf {
                if (logoHeightPx <= 0) {
                    0f
                } else {
                    val index = lazyListState.firstVisibleItemIndex
                    val offset = lazyListState.firstVisibleItemScrollOffset
                    if (index > 0) 1f else (offset.toFloat() / logoHeightPx).coerceIn(0f, 1f)
                }
            }
        }

    val barBlurBackdrop = if (glassAvailable) rememberLayerBackdrop() else null

    top.yukonga.miuix.kmp.basic.Scaffold(
        topBar = {
            GlassTopAppBar(
                backdrop = barBlurBackdrop,
                progressiveBlur = true,
                expandable = false,
                title = "关于",
                defaultWindowInsetsPadding = true,
                scrollBehavior = topAppBarScrollBehavior,
                titleAlpha = { ((scrollProgress.value - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                backgroundAlpha = { if (scrollProgress.value == 1f) 1f else 0f },
                navigationIcon = {
                    GlassIconButton(onClick = back) {
                        val layoutDirection = LocalLayoutDirection.current
                        Icon(
                            modifier =
                                Modifier.size(28.dp).graphicsLayer {
                                    if (layoutDirection == LayoutDirection.Rtl) scaleX = -1f
                                },
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = "返回工具与设置",
                            tint = colorScheme.onBackground,
                        )
                    }
                },
            )
        },
        popupHost = {},
        contentWindowInsets =
            WindowInsets.systemBars
                .add(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier =
                if (barBlurBackdrop != null) Modifier.layerBackdrop(barBlurBackdrop) else Modifier
        ) {
            AboutContent(
                updates = updates,
                innerPadding = innerPadding,
                topAppBarScrollBehavior = topAppBarScrollBehavior,
                lazyListState = lazyListState,
                scrollProgress = scrollProgress,
                onLogoHeightChanged = { logoHeightPx = it },
            )
        }
    }
}

@Composable
private fun AboutContent(
    updates: AppUpdates,
    innerPadding: PaddingValues,
    topAppBarScrollBehavior: ScrollBehavior,
    lazyListState: LazyListState,
    scrollProgress: State<Float>,
    onLogoHeightChanged: (Int) -> Unit,
) {
    val context = LocalContext.current
    val compact = LocalConfiguration.current.screenHeightDp < 540
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val backdrop = if (glassAvailable) rememberLayerBackdrop() else null

    val isInDark = isSystemInDarkTheme()
    val logoTint =
        if (Build.VERSION.SDK_INT >= 31) {
            androidx.compose.ui.res.colorResource(
                if (isInDark) android.R.color.system_accent1_200
                else android.R.color.system_accent1_700
            )
        } else MaterialTheme.colorScheme.primary
    val effectBackground = backdrop != null

    val logoBlend =
        remember(isInDark) {
            if (isInDark) {
                listOf(
                    BlendColorEntry(Color(0xe6a1a1a1), BlurBlendMode.ColorDodge),
                    BlendColorEntry(Color(0x4de6e6e6), BlurBlendMode.LinearLight),
                    BlendColorEntry(Color(0xff1af500), BlurBlendMode.Lab),
                )
            } else {
                listOf(
                    BlendColorEntry(Color(0xcc4a4a4a), BlurBlendMode.ColorBurn),
                    BlendColorEntry(Color(0xff4f4f4f), BlurBlendMode.LinearLight),
                    BlendColorEntry(Color(0xff1af200), BlurBlendMode.Lab),
                )
            }
        }

    val dynamicInk =
        Modifier.then(
            if (backdrop != null) {
                Modifier.textureBlur(
                    backdrop = backdrop,
                    shape = RoundedCornerShape(0.dp),
                    blurRadius = 150f,
                    colors = BlurColors(blendColors = logoBlend),
                    contentBlendMode = ComposeBlendMode.DstIn,
                    enabled = true,
                )
            } else Modifier
        )

    val logoTop = if (compact) 8.dp else 92.dp
    val logoGap = if (compact) 18.dp else 126.dp
    val gapPx = with(density) { logoGap.toPx() }
    var logoHeightDp by remember { mutableStateOf(300.dp) }
    var nameHeight by remember { mutableIntStateOf(0) }
    var versionHeight by remember { mutableIntStateOf(0) }

    val versionEnd = gapPx
    val nameEnd = versionEnd + versionHeight + with(density) { 5.dp.toPx() }
    val iconEnd = nameEnd + nameHeight + with(density) { 12.dp.toPx() }

    val scrollPadding =
        PaddingValues(
            top = innerPadding.calculateTopPadding(),
            start = innerPadding.calculateStartPadding(layoutDirection),
            end = innerPadding.calculateEndPadding(layoutDirection),
        )

    BgEffectBackground(
        dynamicBackground = effectBackground,
        modifier = Modifier.fillMaxSize(),
        bgModifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
        isFullSize = true,
        effectBackground = effectBackground,
        alpha = { 1f - scrollProgress.value },
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        top = scrollPadding.calculateTopPadding() + logoTop,
                        start = scrollPadding.calculateStartPadding(layoutDirection),
                        end = scrollPadding.calculateEndPadding(layoutDirection),
                    )
                    .onSizeChanged { size -> with(density) { logoHeightDp = size.height.toDp() } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(if (compact) 76.dp else 104.dp)
                        .logoFade(lazyListState, nameEnd, iconEnd)
                        .then(dynamicInk),
            ) {
                Icon(
                    modifier = Modifier.requiredSize(if (compact) 142.dp else 196.dp),
                    painter = painterResource(id = R.drawable.eclipse_mono),
                    tint = logoTint,
                    contentDescription = null,
                )
            }
            MiText(
                modifier =
                    Modifier.padding(top = 12.dp, bottom = 5.dp)
                        .onSizeChanged { nameHeight = it.height }
                        .logoFade(lazyListState, versionEnd, nameEnd)
                        .then(dynamicInk),
                text = "定制温控",
                color = colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 35.sp,
            )
            MiText(
                modifier =
                    Modifier.fillMaxWidth()
                        .onSizeChanged { versionHeight = it.height }
                        .logoFade(lazyListState, versionEnd / 2f, versionEnd),
                color = colorScheme.onSurfaceVariantSummary,
                text = BuildConfig.VERSION_NAME,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }

        val minContentHeight =
            (LocalConfiguration.current.screenHeightDp.dp - scrollPadding.calculateTopPadding())
                .coerceAtLeast(0.dp)
        LazyColumn(
            state = lazyListState,
            modifier =
                Modifier.fillMaxSize()
                    .scrollEndHaptic()
                    .overScrollVertical(
                        onOffsetChanged = { topAppBarScrollBehavior.state.overscrollOffset = it }
                    )
                    .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
            contentPadding = scrollPadding,
            overscrollEffect = null,
        ) {
            item(key = "logoSpacer") {
                Spacer(
                    Modifier.fillMaxWidth().height(logoHeightDp + logoTop + logoGap).onSizeChanged {
                        onLogoHeightChanged(it.height)
                    }
                )
            }

            item(key = "about") {
                Column(
                    modifier =
                        Modifier.heightIn(min = minContentHeight)
                            .padding(bottom = innerPadding.calculateBottomPadding() + 12.dp)
                ) {
                    GlassCard(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        colors =
                            GlassCardDefaults.colors(
                                color =
                                    if (effectBackground) GlassCardDefaults.color()
                                    else colorScheme.surfaceContainer
                            ),
                    ) {
                        AuthorRow()
                        ArrowPreference(title = updates.label, onClick = { updates.check() })
                        ArrowPreference(
                            title = "在 GitHub 查看源码",
                            onClick = { context.openProject() },
                        )
                        ArrowPreference(title = "加入我们的 QQ 群聊", onClick = { context.openGroup() })
                    }
                    Spacer(
                        Modifier.height(
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                                WindowInsets.captionBar.asPaddingValues().calculateBottomPadding()
                        )
                    )
                }
            }
        }
    }
}

private fun Modifier.logoFade(list: LazyListState, start: Float, end: Float) = graphicsLayer {
    val progress =
        if (list.firstVisibleItemIndex > 0) 1f
        else
            ((list.firstVisibleItemScrollOffset - start) / (end - start).coerceAtLeast(1f))
                .coerceIn(0f, 1f)
    alpha = 1f - progress
    scaleX = 1f - progress * 0.05f
    scaleY = scaleX
}
