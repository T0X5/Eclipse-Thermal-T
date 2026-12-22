package com.eclipse.thermal

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.Icon as MiIcon
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.toImageVector

private const val projectUrl = "https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android"
private const val groupUrl = "https://qm.qq.com/cgi-bin/qm/qr?k=602395784&jump_from=webapp"

@Composable
internal fun AboutPage(back: () -> Unit) {
    val context = LocalContext.current
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val gradient =
        Brush.verticalGradient(
            listOf(c.primary.copy(if (dark) .22f else .14f), c.surface, c.surface)
        )
    Column(Modifier.fillMaxSize().background(gradient).verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp).height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back, modifier = Modifier.padding(start = 8.dp)) {
                if (mi) MiIcon(MiuixIcons.Symbol.Back.toImageVector(), "返回", tint = c.onSurface)
                else Icon(MiuixIcons.Symbol.Back.toImageVector(), "返回", tint = c.onSurface)
            }
            Spacer(Modifier.weight(1f))
            if (mi) MiText("关于", fontSize = 18.sp, color = c.onSurface)
            else Text("关于", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(56.dp))
        }
        Spacer(Modifier.height(110.dp))
        Surface(
            Modifier.size(100.dp).align(Alignment.CenterHorizontally),
            shape = RoundedCornerShape(28.dp),
            color = Color.White,
        ) {
            Image(
                painterResource(R.drawable.eclipse),
                contentDescription = "定制温控图标",
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "定制温控",
            Modifier.align(Alignment.CenterHorizontally),
            fontSize = 32.sp,
            fontWeight = FontWeight.Medium,
            color = c.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "v${BuildConfig.VERSION_NAME}",
            Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(90.dp))
        Column(Modifier.padding(horizontal = if (mi) 12.dp else 16.dp)) {
            if (mi)
                MiSection {
                    MiRow(
                        title = "在 GitHub 查看源码",
                        summary = "开源仓库与发布",
                        onClick = { openUrl(projectUrl, context) },
                        endActions = { MiNext() },
                    )
                    MiRow(
                        title = "加入 QQ 群",
                        summary = "群号 602395784",
                        onClick = { openUrl(groupUrl, context) },
                        endActions = { MiNext() },
                    )
                }
            else
                Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainer) {
                    Column {
                        AboutLink("在 GitHub 查看源码", "开源仓库与发布", projectUrl, context)
                        AboutLink("加入 QQ 群", "群号 602395784", groupUrl, context)
                    }
                }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun openUrl(url: String, context: android.content.Context) {
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
private fun AboutLink(
    title: String,
    summary: String,
    url: String,
    context: android.content.Context,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = { openUrl(url, context) })
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Text("›", fontSize = 24.sp, color = c.onSurfaceVariant)
    }
}
