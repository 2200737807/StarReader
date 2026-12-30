package com.starreader.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class EInkColors(
    val bg: Color,
    val fg: Color,
    val line: Color,
    val muted: Color,
    val faint: Color,
    val hairline: Color,
)

private val LightColors = EInkColors(
    bg = Color(0xFFFFFFFF),
    fg = Color(0xFF111111),
    line = Color(0xFF111111),
    muted = Color(0xFF6E6E6E),
    faint = Color(0xFFF4F4F4),
    hairline = Color(0xFFDEDEDE),
)

private val DarkColors = EInkColors(
    bg = Color(0xFF000000),
    fg = Color(0xFFF2F2F2),
    line = Color(0xFFF2F2F2),
    muted = Color(0xFF9A9A9A),
    faint = Color(0xFF161616),
    hairline = Color(0xFF3A3A3A),
)

val LocalEInkColors = staticCompositionLocalOf { LightColors }

/** 极简字阶：靠字号、字重与留白建立层级，不用色块与粗边框。 */
object EInkType {
    val display = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
    val title = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold)
    val section = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val eyebrow = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
}

@Composable
fun EInkTheme(invert: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalEInkColors provides if (invert) DarkColors else LightColors) {
        content()
    }
}
