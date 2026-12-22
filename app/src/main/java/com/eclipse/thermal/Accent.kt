package com.eclipse.thermal

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val accents =
    listOf(
        -1 to "跟随系统",
        214 to "海蓝",
        260 to "紫罗兰",
        332 to "玫红",
        18 to "橘红",
        151 to "松绿",
        184 to "青碧",
    )

internal fun accentName(hue: Int) =
    accents.firstOrNull { it.first == hue }?.second ?: "自定义 · ${hue}°"

private fun accent(hue: Int, dark: Boolean): Color {
    val h = hue.toFloat()
    if (dark) return Color.hsl(h, .82f, .78f)
    var low = .22f
    var high = .53f
    repeat(10) {
        val mid = (low + high) / 2
        if (Color.hsl(h, .72f, mid).luminance() > .14f) high = mid else low = mid
    }
    return Color.hsl(h, .72f, low)
}

internal fun ColorScheme.withAccent(hue: Int, dark: Boolean): ColorScheme {
    if (hue !in 0..359) return this
    fun tone(offset: Int, sat: Float, l: Float, d: Float) =
        Color.hsl(((hue + offset) % 360).toFloat(), sat, if (dark) d else l)
    return copy(
        primary = accent(hue, dark),
        onPrimary = if (dark) tone(0, .74f, 1f, .16f) else Color.White,
        primaryContainer = tone(0, .80f, .91f, .25f),
        onPrimaryContainer = tone(0, .74f, .16f, .92f),
        secondary = tone(0, .29f, .34f, .78f),
        onSecondary = tone(0, .26f, 1f, .16f),
        secondaryContainer = tone(0, .38f, .91f, .24f),
        onSecondaryContainer = tone(0, .35f, .16f, .93f),
        tertiary = accent((hue + 48) % 360, dark),
        onTertiary = tone(48, .62f, 1f, .14f),
        tertiaryContainer = tone(48, .6f, .91f, .23f),
        onTertiaryContainer = tone(48, .55f, .15f, .92f),
        surfaceTint = accent(hue, dark),
        inversePrimary = accent(hue, !dark),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccentPicker(vm: Dashboard, system: Color) {
    val dark = isSystemInDarkTheme()
    val c = MaterialTheme.colorScheme
    var custom by remember {
        mutableStateOf(vm.accentHue >= 0 && accents.none { it.first == vm.accentHue })
    }
    var draft by
        remember(vm.accentHue) {
            mutableFloatStateOf(if (vm.accentHue < 0) 214f else vm.accentHue.toFloat())
        }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "强调色",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = c.onSurface,
            )
            TextButton(onClick = { custom = !custom }) { Text(if (custom) "收起" else "自定义") }
        }
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            accents.forEach { (hue, name) ->
                val active = vm.accentHue == hue
                val swatch =
                    remember(hue, dark, system) { if (hue < 0) system else accent(hue, dark) }
                Box(
                    Modifier.weight(1f)
                        .height(46.dp)
                        .clip(CircleShape)
                        .selectable(active, role = Role.RadioButton) {
                            vm.chooseAccent(hue)
                            custom = false
                        }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(34.dp)
                            .then(
                                if (active) Modifier.border(2.dp, swatch, CircleShape) else Modifier
                            )
                            .padding(4.dp)
                            .background(swatch, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ink = if (swatch.luminance() > .18f) Color.Black else Color.White
                        if (active || hue < 0)
                            Text(
                                if (active) "✓" else "A",
                                color = ink,
                                fontSize = 14.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                    }
                }
            }
        }
        if (custom) {
            val preview = remember(draft.roundToInt(), dark) { accent(draft.roundToInt(), dark) }
            val rainbow = remember {
                Brush.horizontalGradient((0..12).map { Color.hsl(it * 30f, .74f, .55f) })
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .height(9.dp)
                            .background(rainbow, CircleShape)
                    )
                    val slider = remember(vm.accentHue) { SliderState(draft, 0, 0f..359f) }
                    slider.value = draft
                    Slider(
                        state = slider,
                        onValueChange = { draft = it },
                        modifier = Modifier.semantics { contentDescription = "自定义色相" },
                        onValueChangeFinished = { vm.chooseAccent(draft.roundToInt()) },
                        colors =
                            SliderDefaults.colors(
                                thumbColor = preview,
                                activeTrackColor = Color.Transparent,
                                inactiveTrackColor = Color.Transparent,
                            ),
                    )
                }
                Box(Modifier.size(26.dp).background(preview, CircleShape))
            }
        }
    }
}
