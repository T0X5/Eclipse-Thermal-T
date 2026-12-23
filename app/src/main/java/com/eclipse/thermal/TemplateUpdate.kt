package com.eclipse.thermal

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.SystemUpdate
import top.yukonga.miuix.kmp.symbol.toImageVector

@Composable
internal fun TemplateUpdateButton(vm: Dashboard) {
    if (!vm.templateUpdate || !vm.linked || vm.conflict) return
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    val update = remember { MiuixIcons.Symbol.SystemUpdate.toImageVector(weight = 620f) }
    val arrow = remember { MiuixIcons.Symbol.ChevronBackward.toImageVector() }
    Surface(
        onClick = { vm.showTemplateUpdate = true },
        enabled = !vm.busy,
        modifier = Modifier.fillMaxWidth(),
        shape = if (mi) MiCorners.cardShape else RoundedCornerShape(24.dp),
        color = if (mi) MiuixTheme.colorScheme.surfaceContainer else lerp(c.surfaceContainer, c.primary, .07f),
    ) {
        Row(
            Modifier.alpha(if (vm.busy) .5f else 1f).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                update,
                contentDescription = null,
                modifier = Modifier.size(40.dp)
                    .background(
                        if (mi) c.primary.copy(alpha = .12f) else c.primary,
                        if (mi) CircleShape else RoundedCornerShape(14.dp),
                    )
                    .padding(9.dp),
                tint = if (mi) c.primary else c.onPrimary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "本地模板有更新",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = c.onSurface,
                )
                Text(
                    if (vm.missingTemplates.isEmpty()) "新增仅充电场景支持" else "缺少 ${vm.missingTemplates.size} 个温控文件，点击查看",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
            Icon(
                arrow,
                contentDescription = null,
                modifier = Modifier.size(16.dp).rotate(180f),
                tint = c.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun TemplateUpdateDetails(missing: List<String>) {
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    val tone = if (mi) MiuixTheme.colorScheme.primary else c.primary
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(tone.copy(alpha = .09f), if (mi) MiCorners.insetShape else RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(remember { MiuixIcons.Symbol.SystemUpdate.toImageVector() }, null, Modifier.size(26.dp), tint = tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (missing.isEmpty()) {
                    Text("新增仅充电场景支持", color = tone, style = MaterialTheme.typography.titleSmall)
                    Text("thermal-chg-only.conf", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("缺少 ${missing.size} 个温控文件", color = tone, style = MaterialTheme.typography.titleSmall)
                    missing.groupBy { it.substringBefore('/') }.forEach { (mode, paths) ->
                        Text(modeNames[mode] ?: mode, style = MaterialTheme.typography.labelLarge)
                        Text(paths.joinToString("\n") { it.substringAfter('/') }, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Text("重新生成会覆盖四套本地模板中的手动修改，当前温控模式不变。", style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
    }
}
