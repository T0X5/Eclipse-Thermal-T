package com.t0x5.thermal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.SpeedConversion
import top.yukonga.miuix.kmp.symbol.toImageVector

@Composable
internal fun OfficialEditor(openHome: () -> Unit) {
    ModeNotice(
        title = "「官方温控」不支持配置编辑",
        note = "切换到定制模式或「官方模板」后，即可编辑温控配置。",
        editor = true,
        onAction = openHome,
    )
}

@Composable
internal fun PerformanceNotice(mode: String?, onAction: () -> Unit) {
    val name = modeNames[mode]
    ModeNotice(
        title = when {
            mode == null -> "需要 Root 权限"
            name != null -> "「$name」不支持性能调节"
            else -> "当前模式不支持性能调节"
        },
        note = if (mode == null) "请在 KernelSU 中为「定制温控T」授权后重试。"
            else "切换到「夏日限定」或「深度定制」后，即可调节频率和温度阈值。",
        action = if (mode == null) "重试连接" else "前往温控页",
        onAction = onAction,
    )
}

@Composable
private fun ModeNotice(
    title: String,
    note: String,
    editor: Boolean = false,
    action: String = "前往温控页",
    onAction: () -> Unit,
) {
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    val icon = remember(editor) {
        if (editor) MiuixIcons.Symbol.Document.toImageVector(weight = 560f)
        else MiuixIcons.Symbol.SpeedConversion.toImageVector(weight = 560f)
    }
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = if (mi) 12.dp else 16.dp)
            .padding(top = 8.dp + LocalTopSpace.current, bottom = LocalDockSpace.current + 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            AdaptiveCard {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(68.dp).background(c.primaryContainer, if (mi) CircleShape else RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, null, Modifier.size(36.dp), tint = c.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium,
                        color = c.onSurface, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(note, style = MaterialTheme.typography.bodyMedium, minLines = 2,
                        color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    ActionButton(action, true, Modifier.widthIn(min = 160.dp).heightIn(min = 46.dp), click = onAction)
                }
            }
        }
    }
}
