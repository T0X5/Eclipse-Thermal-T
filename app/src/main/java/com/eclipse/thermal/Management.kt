package com.eclipse.thermal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch as MiSwitch
import top.yukonga.miuix.kmp.basic.Text as MiText
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ToolHeading(title: String) {
    SmallTitle(title, insideMargin = PaddingValues(start = 16.dp, end = 16.dp, bottom = 7.dp))
}

@Composable
private fun ManagementIcon(kind: Int) {
    val c = MaterialTheme.colorScheme
    val ink =
        when (kind) {
            0 -> c.onPrimaryContainer
            1 -> c.onTertiaryContainer
            else -> c.onSecondaryContainer
        }
    Surface(
        shape = CircleShape,
        color =
            when (kind) {
                0 -> c.primaryContainer
                1 -> c.tertiaryContainer
                else -> c.secondaryContainer
            },
    ) {
        Canvas(Modifier.size(40.dp).padding(9.dp)) {
            val u = size.width / 24f
            val pen = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Float, y: Float, a: Float, b: Float) =
                drawLine(
                    ink,
                    Offset(x * u, y * u),
                    Offset(a * u, b * u),
                    pen.width,
                    StrokeCap.Round,
                )
            when (kind) {
                0 -> {
                    drawRoundRect(
                        ink,
                        Offset(4 * u, 10 * u),
                        Size(16 * u, 11 * u),
                        CornerRadius(3 * u),
                        style = pen,
                    )
                    drawArc(
                        ink,
                        180f,
                        180f,
                        false,
                        Offset(7 * u, 2 * u),
                        Size(10 * u, 11 * u),
                        style = pen,
                    )
                    line(7f, 7.5f, 7f, 10f)
                    line(17f, 7.5f, 17f, 10f)
                    line(12f, 14.5f, 12f, 16.5f)
                }
                1 -> {
                    drawArc(
                        ink,
                        -132f,
                        310f,
                        false,
                        Offset(3 * u, 3 * u),
                        Size(18 * u, 18 * u),
                        style = pen,
                    )
                    line(2.5f, 3f, 2.5f, 8f)
                    line(2.5f, 8f, 7.5f, 8f)
                    line(8f, 12f, 11f, 15f)
                    line(11f, 15f, 16f, 9.5f)
                }
                else -> {
                    val diamond =
                        Path().apply {
                            moveTo(12 * u, 2 * u)
                            lineTo(22 * u, 7 * u)
                            lineTo(12 * u, 12 * u)
                            lineTo(2 * u, 7 * u)
                            close()
                        }
                    drawPath(diamond, ink, style = pen)
                    for (y in listOf(12f, 17f)) {
                        line(2f, y, 12f, y + 5f)
                        line(12f, y + 5f, 22f, y)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingRow(
    kind: Int,
    title: String,
    note: String,
    enabled: Boolean,
    checked: Boolean? = null,
    actionLabel: String = "",
    leadingIcon: @Composable () -> Unit = { ManagementIcon(kind) },
    click: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    if (LocalMi.current) {
        MiRow(
            title = title,
            summary = note,
            startAction = {
                ToolIcon(
                    when (kind) {
                        0 -> ToolGlyph.Lock
                        1 -> ToolGlyph.Boot
                        else -> ToolGlyph.Templates
                    },
                    enabled,
                )
            },
            enabled = enabled,
            insideMargin =
                PaddingValues(horizontal = 20.dp, vertical = if (checked == null) 16.dp else 14.dp),
            onClick = click,
            endActions = {
                if (checked != null)
                    MiSwitch(checked = checked, enabled = enabled, onCheckedChange = null)
                else MiNext()
            },
        )
        return
    }
    val top = if (kind == 0) 26.dp else 6.dp
    val bottom = if (kind == 2) 26.dp else 6.dp
    Surface(
        onClick = click,
        enabled = enabled,
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = c.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 80.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leadingIcon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                )
                Text(note, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            if (checked != null)
                Switch(checked = checked, onCheckedChange = null, enabled = enabled)
            else
                Text(
                    "$actionLabel  ›",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) c.primary else c.outline,
                )
        }
    }
}

@Composable
internal fun Management(vm: Dashboard, enabled: Boolean, confirm: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val mi = LocalMi.current
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (mi) 0.dp else 3.dp),
    ) {
        if (mi) {
            ToolHeading("配置管理")
            if (vm.conflict)
                MiText(
                    "原模块正在管理温控，仅可查看",
                    Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp),
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
        } else {
            Text(
                "配置管理",
                Modifier.padding(start = 8.dp, bottom = 6.dp),
                style = MaterialTheme.typography.titleSmall,
                color = c.primary,
                fontWeight = FontWeight.SemiBold,
            )
            if (vm.conflict) Text("原模块正在管理温控，当前只读。", Modifier.padding(8.dp), color = c.error)
        }
        val entries: @Composable () -> Unit = {
            SettingRow(
                0,
                "锁定系统配置",
                if (vm.mode == "official" && !vm.locked) "官方温控无需锁定"
                else if (mi && vm.locked) "恢复官方温控时自动解锁"
                else if (vm.locked) "已锁定 · 恢复官方温控时自动解锁" else "防止系统覆盖温控配置",
                enabled && (vm.mode != "official" || vm.locked),
                vm.locked,
            ) {
                confirm("锁定")
            }
            SettingRow(
                1,
                "开机检查",
                when {
                    !vm.ready -> "请先生成本地模板"
                    vm.boot -> "需允许自启动和 Root 权限"
                    mi -> "自动补齐缺失配置"
                    else -> "开机后检查并补齐缺失配置"
                },
                enabled && (vm.ready || vm.boot),
                vm.boot,
            ) {
                vm.boot = !vm.boot
                vm.prefs.edit { putBoolean("boot", vm.boot) }
            }
        }
        val templates: @Composable () -> Unit = {
            SettingRow(
                2,
                "本地模板",
                when {
                    vm.templateUpdate -> "模板有更新 · 重新生成将覆盖本地编辑"
                    vm.ready -> "从原厂配置重新生成四套模板"
                    else -> "从原厂配置生成四套模板"
                },
                enabled,
                actionLabel = if (vm.ready) "重新生成" else "生成",
            ) {
                confirm("生成")
            }
        }
        if (mi) {
            Block { entries() }
            Spacer(Modifier.height(12.dp))
            Block { templates() }
        } else {
            entries()
            templates()
        }
    }
}
