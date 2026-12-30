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

val LocalEInkColors = staticCompositionLocalOf {
    EInkColors(
        bg = Color.White,
        fg = Color.Black,
        line = Color.Black,
        muted = Color(0xFF555555),
        faint = Color(0xFFF0F0F0),
        hairline = Color(0xFFBDBDBD),
    )
}

/** Shared typographic scale. Pure weight/size/spacing contrast instead of decoration. */
object EInkType {
    val display = TextStyle(fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    val title = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)
    val section = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val eyebrow = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
}

@Composable
fun EInkTheme(invert: Boolean, content: @Composable () -> Unit) {
    val colors = if (invert) {
        EInkColors(
            bg = Color.Black,
            fg = Color.White,
            line = Color.White,
            muted = Color(0xFFBBBBBB),
            faint = Color(0xFF1A1A1A),
            hairline = Color(0xFF555555),
        )
    } else {
        EInkColors(
            bg = Color.White,
            fg = Color.Black,
            line = Color.Black,
            muted = Color(0xFF555555),
            faint = Color(0xFFF0F0F0),
            hairline = Color(0xFFBDBDBD),
        )
    }
    CompositionLocalProvider(LocalEInkColors provides colors) {
        content()
    }
}
