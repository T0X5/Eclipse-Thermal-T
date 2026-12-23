package com.eclipse.thermal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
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
    AppSheet(onDismissRequest = onDismiss) {
        val c = MiuixTheme.colorScheme
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "保存温控配置",
                    Modifier.fillMaxWidth().semantics { heading() }.padding(vertical = 6.dp),
                    style = MiuixTheme.textStyles.title3,
                    fontWeight = FontWeight.Medium,
                    color = c.onSurface,
                    textAlign = TextAlign.Center,
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        remember { MiuixIcons.Symbol.Document.toImageVector(weight = 480f) },
                        null,
                        Modifier.size(28.dp),
                        tint = c.primary,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            filename,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.onSurface,
                        )
                        Text(
                            "来源：$source · $lines 行",
                            fontSize = 14.sp,
                            color = c.onSurfaceVariantSummary,
                        )
                    }
                }
                Text(
                    "保存到",
                    Modifier.padding(start = 12.dp, top = 4.dp),
                    fontSize = 14.sp,
                    color = c.onSurfaceVariantSummary,
                )
                MiSection {
                    Column(Modifier.fillMaxWidth().selectableGroup()) {
                        targets.forEach { (id, label) ->
                            MiOption(if (id == "both") "同时保存到两处" else label, id == destination) {
                                onSelect(id)
                            }
                        }
                    }
                }
                Text(
                    when {
                        lines == 0 -> "将用空配置覆盖目标中的同名文件。"
                        destination == "both" -> "将覆盖两处的同名文件，请核对温控参数和格式。"
                        else -> "将覆盖同名文件，请核对温控参数和格式。"
                    },
                    Modifier.padding(horizontal = 12.dp),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (lines == 0) c.error else c.onSurfaceVariantSummary,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val button = Modifier.weight(1f).heightIn(min = 50.dp)
                ActionButton("取消", true, button, primary = false, click = onDismiss)
                ActionButton("保存", true, button, click = onSave)
            }
        }
    }
}
