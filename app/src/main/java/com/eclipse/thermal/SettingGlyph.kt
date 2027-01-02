package com.eclipse.thermal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

internal enum class ToolGlyph(val path: String) {
    About(
        "M6 2H14L21 9V20Q21 22 19 22H5Q3 22 3 20V4Q3 2 6 2Z M12 9A2.4 2.4 0 1 0 12 13.8A2.4 2.4 0 1 0 12 9Z M7 19C7 14 17 14 17 19Z"
    ),
    Theme(
        "M2 5Q2 2 5 2H9Q10.5 2 10.5 3.5V12Q10.5 13.5 9 13.5H3.5Q2 13.5 2 12Z M13 3.5Q13 2 14.5 2H19Q22 2 22 5V7Q22 8.5 20.5 8.5H14.5Q13 8.5 13 7Z M2 17.5Q2 16 3.5 16H9Q10.5 16 10.5 17.5V20.5Q10.5 22 9 22H5Q2 22 2 19Z M13 12.5Q13 11 14.5 11H20.5Q22 11 22 12.5V19Q22 22 19 22H14.5Q13 22 13 20.5Z"
    ),
    Lock(
        "M4 11Q4 9 6 9V7A6 6 0 0 1 18 7V9Q20 9 20 11V19Q20 22 17 22H7Q4 22 4 19Z M8.6 9H15.4V7A3.4 3.4 0 0 0 8.6 7Z M10.9 15.7A2 2 0 1 1 13.1 15.7V18H10.9Z"
    ),
    Boot("M10.5 2H13.5V12H10.5Z M7 3.5A10 10 0 1 0 17 3.5L15.5 6.1A7 7 0 1 1 8.5 6.1Z"),
    Brightness(
        "M12 6.5A5.5 5.5 0 1 1 12 17.5A5.5 5.5 0 1 1 12 6.5Z M11 1H13V5H11Z M11 19H13V23H11Z M1 11H5V13H1Z M19 11H23V13H19Z M3.5 5L5 3.5L7.7 6.2L6.2 7.7Z M16.3 17.8L17.8 16.3L20.5 19L19 20.5Z M3.5 19L6.2 16.3L7.7 17.8L5 20.5Z M16.3 6.2L19 3.5L20.5 5L17.8 7.7Z"
    ),
    Templates(
        "M2 7L12 2L22 7L12 12Z M2 12L5 10.5L12 14L19 10.5L22 12L12 17Z M2 17L5 15.5L12 19L19 15.5L22 17L12 22Z"
    ),
    Operation("M3 6H15V2L22 8L15 14V10H3Z M21 18H9V22L2 16L9 10V14H21Z"),
    Source("M2 6Q2 3 5 3H10L13 6H19Q22 6 22 9V18Q22 21 19 21H5Q2 21 2 18Z"),
    Process("M2 6H6V4H10V6H22V9H10V11H6V9H2Z M2 15H14V13H18V15H22V18H18V20H14V18H2Z"),
    Monet(
        "M12 2C5 2 1 7 1 12C1 18 6 22 12 22C16 22 13 18 15 17C17 16 23 18 23 12C23 6 18 2 12 2Z M4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0 M7.5 7.8a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0 M13 7.4a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0 M17 11.5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0"
    ),
    ScreenScale(
        "M4 3H20Q23 3 23 6V15Q23 18 20 18H4Q1 18 1 15V6Q1 3 4 3Z M4 5H20Q21 5 21 6V15Q21 16 20 16H4Q3 16 3 15V6Q3 5 4 5Z M6 20H18V22H6Z M5 10H7V12H10V14H5Z M14 7H19V11H17V9H14Z"
    ),
    BackGesture(
        "M4 6H15A1 1 0 0 1 15 8H4A1 1 0 0 1 4 6Z M4 11H12A1 1 0 0 1 12 13H4A1 1 0 0 1 4 11Z M4 16H15A1 1 0 0 1 15 18H4A1 1 0 0 1 4 16Z M20.7 7.7A1 1 0 0 0 19.3 7.7L15.7 11.3A1 1 0 0 0 15.7 12.7L19.3 16.3A1 1 0 0 0 20.7 14.9L17.8 12L20.7 9.1A1 1 0 0 0 20.7 7.7Z"
    ),
    Floating(
        "M3 6Q3 2 7 2H17Q21 2 21 6V12H18.5V6Q18.5 4.5 17 4.5H7Q5.5 4.5 5.5 6V12H3Z M5 14H19A4 4 0 0 1 19 22H5A4 4 0 0 1 5 14Z M4 18a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0"
    ),
    Blur(
        "M11 2A10 10 0 0 0 11 22Z M13.5 3H16V5.5H13.5Z M13.5 8H16V10.5H13.5Z M13.5 13H16V15.5H13.5Z M13.5 18H16V20.5H13.5Z M18.5 8H21V10.5H18.5Z M18.5 13H21V15.5H18.5Z"
    ),
    Glass(
        "M12 1C10 4 3.5 10 3.5 14A8.5 8.5 0 0 0 20.5 14C20.5 10 14 4 12 1Z M6 14H8.5Q9 17 12 17.5V20Q6.5 19.5 6 14Z"
    ),
}

@Composable internal fun miInk() = if (isSystemInDarkTheme()) Color.White else Color.Black

@Composable
internal fun ToolIcon(
    glyph: ToolGlyph,
    enabled: Boolean = true,
    tint: Color = if (LocalMi.current) miInk() else MaterialTheme.colorScheme.primary,
    compact: Boolean = LocalMi.current,
) {
    val path =
        remember(glyph) {
            PathParser().parsePathString(glyph.path).toPath().apply {
                fillType = PathFillType.EvenOdd
            }
        }
    val icon = if (compact) Modifier.padding(end = 6.dp).size(22.dp) else Modifier.size(24.dp)
    Canvas(icon) {
        scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, tint, alpha = if (enabled) 1f else .38f)
        }
    }
}
