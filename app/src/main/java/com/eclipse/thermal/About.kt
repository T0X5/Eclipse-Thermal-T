package com.eclipse.thermal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector

private const val projectUrl = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android"
private const val groupNumber = "602395784"

private fun Context.openGroup() {
    getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("定制温控 QQ 群", groupNumber))
    val intent =
        Intent(
                Intent.ACTION_VIEW,
                Uri.parse(
                    "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$groupNumber&card_type=group&source=qrcode"
                ),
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
    val context = LocalContext.current
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val mi = LocalMi.current
    val dark = isSystemInDarkTheme()
    val c = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val ink = lerp(c.primary, c.tertiary, .42f)
    val logo = remember(ink, c.primary) { Brush.horizontalGradient(listOf(c.primary, ink)) }
    BoxWithConstraints(
        Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            fun glow(x: Float, y: Float, color: Color, r: Float) =
                Brush.radialGradient(
                    listOf(color.copy(alpha = if (dark) .24f else .32f), color.copy(alpha = 0f)),
                    Offset(w * x, h * y),
                    maxOf(w, h) * r,
                )
            val upper = glow(.02f, .11f, lerp(Color(0xFFB4B5FF), c.primary, .14f), .49f)
            val left = glow(.02f, .76f, Color(0xFFFF85B8), .54f)
            val right = glow(1f, .84f, Color(0xFF75B8FF), .46f)
            val base = if (dark) Color(0xFF111116) else Color(0xFFFFFBFF)
            onDrawBehind {
                drawRect(base)
                drawRect(upper)
                drawRect(left)
                drawRect(right)
            }
        }
    ) {
        val space = (maxHeight * .155f).coerceIn(22.dp, 140.dp)
        val wide = maxWidth > maxHeight
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 56.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (wide) 10.dp else space))
            Column(
                Modifier.graphicsLayer {
                    val progress = (scroll.value / 180.dp.toPx()).coerceIn(0f, 1f)
                    alpha = 1f - progress
                    translationY = scroll.value * .15f
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painterResource(R.drawable.eclipse_mono),
                    null,
                    Modifier.size(if (wide) 66.dp else 92.dp).graphicsLayer {
                        scaleX = 1.94f
                        scaleY = 1.94f
                    },
                    tint = c.primary,
                )
                Spacer(Modifier.height(17.dp))
                Text(
                    "定制温控",
                    style =
                        TextStyle(
                            brush = logo,
                            fontSize = 35.sp,
                            lineHeight = 44.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.sp,
                        ),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    fontSize = 14.sp,
                    color = c.onSurface.copy(alpha = .78f),
                )
            }
            Spacer(Modifier.height(if (wide) 26.dp else space * .92f))
            Surface(
                Modifier.padding(horizontal = if (mi) 12.dp else 16.dp)
                    .widthIn(max = 530.dp)
                    .fillMaxWidth(),
                color =
                    (if (dark) c.surfaceContainerHigh else Color.White).copy(
                        alpha = if (dark) .78f else .69f
                    ),
                shape = if (mi) MiCorners.cardShape else RoundedCornerShape(28.dp),
            ) {
                Column {
                    AboutLink("在 GitHub 查看源码") {
                        runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(projectUrl))
                                )
                            }
                            .onFailure {
                                Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT).show()
                            }
                    }
                    AboutLink("加入 QQ 群", groupNumber) { context.openGroup() }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .height(56.dp)
                .graphicsLayer { alpha = (scroll.value / 120.dp.toPx()).coerceIn(0f, 1f) }
                .background(c.surface)
        )
        IconButton(onClick = back, modifier = Modifier.padding(start = 10.dp, top = 4.dp)) {
            Icon(
                remember { MiuixIcons.Symbol.Back.toImageVector(weight = 460f) },
                "返回工具与设置",
                Modifier.size(26.dp).graphicsLayer {
                    if (layoutDirection == LayoutDirection.Rtl) scaleX = -1f
                },
                tint = c.onSurface,
            )
        }
    }
}

@Composable
private fun AboutLink(title: String, detail: String? = null, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = click)
            .heightIn(min = 58.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            Modifier.weight(1f),
            color = c.onSurface,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        if (detail != null) Text(detail, color = c.onSurfaceVariant, fontSize = 14.sp)
        MiNext()
    }
}
