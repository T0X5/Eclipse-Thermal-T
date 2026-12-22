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
import kotlinx.coroutines.flow.onEach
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

private const val projectUrl = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android"
private const val groupNumber = "602395784"

private fun Context.openGroup() {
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
internal fun AboutPage(back: () -> Unit) {
    val topAppBarScrollBehavior = MiuixScrollBehavior()
    val lazyListState = rememberLazyListState()
    var logoHeightPx by remember { mutableIntStateOf(0) }

    val scrollProgress by remember {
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

    val enableBlur = glassAvailable
    val barBlurBackdrop = if (enableBlur) rememberLayerBackdrop() else null

    top.yukonga.miuix.kmp.basic.Scaffold(
        topBar = {
            GlassTopAppBar(
                backdrop = barBlurBackdrop,
                progressiveBlur = true,
                expandable = false,
                title = "关于",
                defaultWindowInsetsPadding = true,
                scrollBehavior = topAppBarScrollBehavior,
                titleAlpha = { ((scrollProgress - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                backgroundAlpha = { if (scrollProgress == 1f) 1f else 0f },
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
    innerPadding: PaddingValues,
    topAppBarScrollBehavior: ScrollBehavior,
    lazyListState: LazyListState,
    scrollProgress: Float,
    onLogoHeightChanged: (Int) -> Unit,
) {
    val context = LocalContext.current
    val compact = LocalConfiguration.current.screenHeightDp < 540
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val backdrop = if (glassAvailable) rememberLayerBackdrop() else null

    val isInDark = isSystemInDarkTheme()
    val rabbitTint =
        if (Build.VERSION.SDK_INT >= 31) {
            androidx.compose.ui.res.colorResource(
                if (isInDark) android.R.color.system_accent1_200
                else android.R.color.system_accent1_700
            )
        } else MaterialTheme.colorScheme.primary
    val enableBlur = glassAvailable
    val effectBackground =
        remember(enableBlur) { enableBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU }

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
            if (enableBlur && backdrop != null) {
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

    // Logo parallax/fade tracking
    var logoHeightDp by remember { mutableStateOf(300.dp) }
    var logoAreaY by remember { mutableFloatStateOf(0f) }
    var iconY by remember { mutableFloatStateOf(0f) }
    var projectNameY by remember { mutableFloatStateOf(0f) }
    var versionCodeY by remember { mutableFloatStateOf(0f) }

    var iconProgress by remember { mutableFloatStateOf(0f) }
    var projectNameProgress by remember { mutableFloatStateOf(0f) }
    var versionCodeProgress by remember { mutableFloatStateOf(0f) }
    var initialLogoAreaY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemScrollOffset }
            .onEach { offset ->
                if (lazyListState.firstVisibleItemIndex > 0) {
                    if (iconProgress != 1f) iconProgress = 1f
                    if (projectNameProgress != 1f) projectNameProgress = 1f
                    if (versionCodeProgress != 1f) versionCodeProgress = 1f
                    return@onEach
                }

                if (initialLogoAreaY == 0f && logoAreaY > 0f) {
                    initialLogoAreaY = logoAreaY
                }
                val refLogoAreaY = if (initialLogoAreaY > 0f) initialLogoAreaY else logoAreaY

                val stage1TotalLength = refLogoAreaY - versionCodeY
                val stage2TotalLength = versionCodeY - projectNameY
                val stage3TotalLength = projectNameY - iconY

                val versionCodeDelay = stage1TotalLength * 0.5f
                versionCodeProgress =
                    ((offset.toFloat() - versionCodeDelay) /
                            (stage1TotalLength - versionCodeDelay).coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                projectNameProgress =
                    ((offset.toFloat() - stage1TotalLength) / stage2TotalLength.coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                iconProgress =
                    ((offset.toFloat() - stage1TotalLength - stage2TotalLength) /
                            stage3TotalLength.coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
            }
            .collect {}
    }

    val scrollPadding =
        PaddingValues(
            top = innerPadding.calculateTopPadding(),
            start = innerPadding.calculateStartPadding(layoutDirection),
            end = innerPadding.calculateEndPadding(layoutDirection),
        )
    val logoPadding =
        PaddingValues(
            top = innerPadding.calculateTopPadding() + if (compact) 0.dp else 40.dp,
            start = innerPadding.calculateStartPadding(layoutDirection),
            end = innerPadding.calculateEndPadding(layoutDirection),
        )

    BgEffectBackground(
        dynamicBackground = effectBackground && scrollProgress < 1f,
        modifier = Modifier.fillMaxSize(),
        bgModifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
        isFullSize = true,
        effectBackground = effectBackground,
        alpha = { 1f - scrollProgress },
    ) {
        // Logo area
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        top = logoPadding.calculateTopPadding() + (if (compact) 8.dp else 52.dp),
                        start = logoPadding.calculateStartPadding(layoutDirection),
                        end = logoPadding.calculateEndPadding(layoutDirection),
                    )
                    .onSizeChanged { size -> with(density) { logoHeightDp = size.height.toDp() } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(if (compact) 76.dp else 104.dp)
                        .graphicsLayer {
                            alpha = 1 - iconProgress
                            scaleX = 1 - (iconProgress * 0.05f)
                            scaleY = 1 - (iconProgress * 0.05f)
                        }
                        .then(dynamicInk)
                        .onGloballyPositioned { coordinates ->
                            if (iconY != 0f) return@onGloballyPositioned
                            val y = coordinates.positionInWindow().y
                            val size = coordinates.size
                            iconY = y + size.height
                        },
            ) {
                Icon(
                    modifier = Modifier.requiredSize(if (compact) 142.dp else 196.dp),
                    painter = painterResource(id = R.drawable.eclipse_mono),
                    tint = rabbitTint,
                    contentDescription = null,
                )
            }
            MiText(
                modifier =
                    Modifier.padding(top = 12.dp, bottom = 5.dp)
                        .onGloballyPositioned { coordinates ->
                            if (projectNameY != 0f) return@onGloballyPositioned
                            val y = coordinates.positionInWindow().y
                            val size = coordinates.size
                            projectNameY = y + size.height
                        }
                        .graphicsLayer {
                            alpha = 1 - projectNameProgress
                            scaleX = 1 - (projectNameProgress * 0.05f)
                            scaleY = 1 - (projectNameProgress * 0.05f)
                        }
                        .then(dynamicInk),
                text = "定制温控",
                color = colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 35.sp,
            )
            MiText(
                modifier =
                    Modifier.fillMaxWidth()
                        .graphicsLayer {
                            alpha = 1 - versionCodeProgress
                            scaleX = 1 - (versionCodeProgress * 0.05f)
                            scaleY = 1 - (versionCodeProgress * 0.05f)
                        }
                        .onGloballyPositioned { coordinates ->
                            if (versionCodeY != 0f) return@onGloballyPositioned
                            val y = coordinates.positionInWindow().y
                            val size = coordinates.size
                            versionCodeY = y + size.height
                        },
                color = colorScheme.onSurfaceVariantSummary,
                text = BuildConfig.VERSION_NAME,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }

        // Scrollable content
        LazyColumn(
            state = lazyListState,
            modifier =
                Modifier.fillMaxSize()
                    .scrollEndHaptic()
                    .overScrollVertical(
                        onOffsetChanged = { topAppBarScrollBehavior.state.overscrollOffset = it }
                    )
                    .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
            contentPadding =
                PaddingValues(
                    top = scrollPadding.calculateTopPadding(),
                    start = scrollPadding.calculateStartPadding(layoutDirection),
                    end = scrollPadding.calculateEndPadding(layoutDirection),
                ),
            overscrollEffect = null,
        ) {
            item(key = "logoSpacer") {
                Box(
                    Modifier.fillMaxWidth()
                        .height(
                            logoHeightDp +
                                (if (compact) 8.dp else 52.dp) +
                                logoPadding.calculateTopPadding() -
                                scrollPadding.calculateTopPadding() +
                                (if (compact) 18.dp else 126.dp)
                        )
                        .onSizeChanged { size -> onLogoHeightChanged(size.height) }
                        .onGloballyPositioned { coordinates ->
                            val y = coordinates.positionInWindow().y
                            val size = coordinates.size
                            logoAreaY = y + size.height
                        },
                    contentAlignment = Alignment.TopCenter,
                    content = {},
                )
            }

            item(key = "about") {
                Column(
                    modifier =
                        Modifier.fillParentMaxHeight()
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
                        ArrowPreference(
                            title = "在 GitHub 查看源码",
                            onClick = {
                                runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, projectUrl.toUri())
                                        )
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT)
                                            .show()
                                    }
                            },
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
