package com.eclipse.thermal

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.squircle.addSquircleRect

internal object MiCorners {
    val hero = 26.dp
    val card = 22.dp
    val tile = 20.dp
    val inset = 16.dp
    val compact = 13.dp
    val action = 20.dp
    val sheet = 30.dp
    val dialog = 32.dp

    val cardShape: Shape = Continuous(card)
    val insetShape: Shape = Continuous(inset)

    private data class Continuous(val radius: Dp) : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density,
        ): Outline {
            val px = with(density) { radius.toPx() }
            return Outline.Generic(
                Path().apply {
                    addSquircleRect(
                        size.width,
                        size.height,
                        px,
                        squircleEnabled = android.os.Build.VERSION.SDK_INT >= 33,
                    )
                }
            )
        }
    }
}
