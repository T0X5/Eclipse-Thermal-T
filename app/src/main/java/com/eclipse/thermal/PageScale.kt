package com.eclipse.thermal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Slider as MiSlider
import top.yukonga.miuix.kmp.basic.SliderDefaults as MiSliderDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val MIN_SCALE = 85
internal const val MAX_SCALE = 120
private const val SCALE_STEP = 5
private const val SCALE_STEPS = (MAX_SCALE - MIN_SCALE) / SCALE_STEP - 1
private const val SCALE_TITLE = "界面缩放"
private const val SCALE_SUMMARY = "调整全局显示比例"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageScaleSetting(vm: Dashboard) {
    val current = vm.pageScale
    var preview by remember(current) { mutableIntStateOf(current) }
    var editing by remember { mutableStateOf(false) }
    val range = MIN_SCALE.toFloat()..MAX_SCALE.toFloat()
    val slider =
        Modifier.fillMaxWidth().semantics {
            contentDescription = SCALE_TITLE
            stateDescription = "$preview%"
        }
    val move: (Float) -> Unit = { preview = (it / SCALE_STEP).roundToInt() * SCALE_STEP }
    val finish: () -> Unit = { vm.setScale(preview) }
    if (LocalMi.current) {
        ArrowPreference(
            title = SCALE_TITLE,
            summary = SCALE_SUMMARY,
            insideMargin = PaddingValues(20.dp, 14.dp),
            startAction = { ToolIcon(ToolGlyph.ScreenScale) },
            endActions = {
                Text(
                    "$preview%",
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    style = MiuixTheme.textStyles.body2,
                )
            },
            onClick = { editing = true },
            holdDownState = editing,
            bottomAction = {
                MiSlider(
                    value = preview.toFloat(),
                    onValueChange = move,
                    onValueChangeFinished = finish,
                    valueRange = range,
                    modifier = slider,
                    steps = SCALE_STEPS,
                    showKeyPoints = true,
                    hapticEffect = MiSliderDefaults.SliderHapticEffect.Step,
                )
            },
        )
    } else {
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button) { editing = true }
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToolIcon(ToolGlyph.ScreenScale)
            Column(Modifier.weight(1f)) {
                Text(SCALE_TITLE, style = MaterialTheme.typography.titleMedium)
                Text(
                    SCALE_SUMMARY,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Text("$preview%", style = MaterialTheme.typography.titleSmall, color = colors.primary)
            Text("›", fontSize = 24.sp, color = colors.onSurfaceVariant)
        }
        val state = remember { SliderState(current.toFloat(), SCALE_STEPS, range) }
        state.value = preview.toFloat()
        Slider(
            state = state,
            onValueChange = move,
            onValueChangeFinished = finish,
            modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp).then(slider),
        )
    }
    if (editing) {
        var draft by remember(current) { mutableIntStateOf(current) }
        val dismiss = { editing = false }
        AppDialog(
            onDismissRequest = dismiss,
            title = { Text(SCALE_TITLE) },
            text = {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { draft -= SCALE_STEP },
                            enabled = draft >= MIN_SCALE + SCALE_STEP,
                            modifier = Modifier.semantics { contentDescription = "缩小 5%" },
                        ) {
                            Text("−", fontSize = 24.sp)
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text("$draft%", style = MaterialTheme.typography.titleLarge)
                        }
                        IconButton(
                            onClick = { draft += SCALE_STEP },
                            enabled = draft <= MAX_SCALE - SCALE_STEP,
                            modifier = Modifier.semantics { contentDescription = "放大 5%" },
                        ) {
                            Text("+", fontSize = 24.sp)
                        }
                    }
                    TextButton(onClick = { draft = 100 }, enabled = draft != 100) { Text("重置") }
                }
            },
            dismissButton = { DialogCancel(dismiss) { Text("取消") } },
            confirmButton = {
                DialogConfirm({
                    dismiss()
                    vm.setScale(draft)
                }) {
                    Text("确定")
                }
            },
        )
    }
}
