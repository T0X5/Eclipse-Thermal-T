package com.t0x5.thermal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiSaveSheet(
    filename: String,
    source: String,
    lines: Int,
    targets: List<Pair<String, String>>,
    destination: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AppSheet(onDismissRequest = onDismiss) { finish ->
        val c = MiuixTheme.colorScheme
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "保存温控配置",
                    Modifier.fillMaxWidth().semantics { heading() }.padding(vertical = 4.dp),
                    style = MiuixTheme.textStyles.title3,
                    fontWeight = FontWeight.Medium,
                    color = c.onSurface,
                    textAlign = TextAlign.Center,
                )
                MiSection {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            remember { MiuixIcons.Symbol.Document.toImageVector(weight = 480f) },
                            null,
                            Modifier.size(24.dp),
                            tint = c.primary,
                        )
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                filename,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                color = c.onSurface,
                            )
                            val count = if (lines == 0) "0 行 · 空配置" else "$lines 行"
                            Text(
                                "来源：$source · $count",
                                fontSize = 14.sp,
                                color = c.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
                Text(
                    "保存到",
                    Modifier.padding(start = 16.dp, top = 4.dp).semantics { heading() },
                    fontSize = 14.sp,
                    color = c.onSurfaceVariantSummary,
                )
                MiSection {
                    Column(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
                        targets.forEach { (id, label) ->
                            SaveTargetRow(id, label, id == destination) { onSelect(id) }
                        }
                    }
                }
            }
            Text(
                if (destination != "mod")
                    "写入系统配置后若有改动将自动重启温控服务生效；内容未变化时不重启。"
                else
                    "仅保存到本地模板，下次应用该模式时生效，不重启温控服务。",
                fontSize = 12.sp,
                color = c.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val button = Modifier.weight(1f).heightIn(min = 50.dp)
                ActionButton("取消", true, button, primary = false, click = { finish(onDismiss) })
                ActionButton("保存", true, button, click = { finish(onSave) })
            }
        }
    }
}

@Composable
private fun SaveTargetRow(id: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val icon =
        remember(id) {
            val symbol =
                when (id) {
                    "sys" -> MiuixIcons.Symbol.Settings
                    "mod" -> MiuixIcons.Symbol.Folder
                    "both" -> MiuixIcons.Symbol.Layers
                    else -> MiuixIcons.Symbol.Save
                }
            symbol.toImageVector(weight = 480f)
        }
    Row(
        Modifier.fillMaxWidth()
            .clip(MiCorners.insetShape)
            .background(if (selected) c.primary.copy(alpha = 0.10f) else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (selected) c.primary else c.onSurface)
        Text(
            if (id == "both") "同时保存到两处" else label,
            Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) c.primary else c.onSurface,
        )
        RadioButton(selected, null)
    }
}
