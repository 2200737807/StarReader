package com.starreader.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class EInkColors(
    val bg: Color,
    val fg: Color,
    val line: Color,
    val muted: Color,
)

val LocalEInkColors = staticCompositionLocalOf {
    EInkColors(Color.White, Color.Black, Color.Black, Color(0xFF555555))
}

@Composable
fun EInkTheme(invert: Boolean, content: @Composable () -> Unit) {
    val colors = if (invert) {
        EInkColors(Color.Black, Color.White, Color.White, Color(0xFFBBBBBB))
    } else {
        EInkColors(Color.White, Color.Black, Color.Black, Color(0xFF555555))
    }
    CompositionLocalProvider(LocalEInkColors provides colors) {
        content()
    }
}
