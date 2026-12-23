package com.eclipse.thermal

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal const val MIN_SCALE = 85
internal const val MAX_SCALE = 120

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageScaleSetting(vm: Dashboard) {
    val mi = LocalMi.current
    val colors = MaterialTheme.colorScheme
    val current = vm.pageScale
    var preview by remember(current) { mutableIntStateOf(current) }
    val range = MIN_SCALE.toFloat()..MAX_SCALE.toFloat()
    val slider =
        Modifier.fillMaxWidth().semantics {
            contentDescription = "页面缩放"
            stateDescription = "$preview%"
        }
    val move: (Float) -> Unit = { preview = (it / 5f).roundToInt() * 5 }
    val finish: () -> Unit = { vm.setScale(preview) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("页面缩放", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(
                "$preview%",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    preview = 100
                    vm.setScale(100)
                },
                enabled = preview != 100,
            ) {
                Text("重置")
            }
        }
        if (mi)
            top.yukonga.miuix.kmp.basic.Slider(
                value = preview.toFloat(),
                onValueChange = move,
                onValueChangeFinished = finish,
                valueRange = range,
                modifier = slider,
                height = 18.dp,
            )
        else {
            val state = remember {
                SliderState(current.toFloat(), (MAX_SCALE - MIN_SCALE) / 5 - 1, range)
            }
            state.value = preview.toFloat()
            Slider(
                state = state,
                onValueChange = move,
                onValueChangeFinished = finish,
                modifier = slider,
            )
        }
    }
}
