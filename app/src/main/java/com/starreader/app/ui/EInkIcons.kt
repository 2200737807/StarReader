package com.starreader.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class EInkIconType {
    SHELF, DISCOVER, MY, SEARCH, PLUS, BACK, TOC, AUDIO, BOOKMARK, CHECK, CLOSE,
    GRID, LIST, SORT, SOURCE, REPLACE, RECORD, INFO, SETTINGS, FILE, REFRESH,
    DELETE, EDIT, STAR, CHEVRON_RIGHT, CHEVRON_DOWN, PLAY, PAUSE, STOP, FLIP, TEXT, MORE,
}

/** Line icons drawn on a 24x24 grid. No font dependency, no animation, crisp on e-ink. */
@Composable
fun EInkIcon(
    type: EInkIconType,
    modifier: Modifier = Modifier,
    color: Color = LocalEInkColors.current.fg,
    iconSize: Dp = 20.dp,
    strokeWidth: Dp = 1.5.dp,
) {
    Canvas(modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color = color, start = p(x1, y1), end = p(x2, y2), strokeWidth = sw, cap = StrokeCap.Round)
        }
        fun rect(x: Float, y: Float, w: Float, h: Float) {
            drawRect(color = color, topLeft = p(x, y), size = Size(w * u, h * u), style = stroke)
        }
        fun circle(cx: Float, cy: Float, r: Float) {
            drawCircle(color = color, radius = r * u, center = p(cx, cy), style = stroke)
        }
        fun dot(cx: Float, cy: Float, r: Float) {
            drawCircle(color = color, radius = r * u, center = p(cx, cy))
        }
        fun poly(vararg pts: Float, close: Boolean = false) {
            val path = Path()
            var i = 0
            while (i + 1 < pts.size) {
                val x = pts[i] * u
                val y = pts[i + 1] * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                i += 2
            }
            if (close) path.close()
            drawPath(path = path, color = color, style = stroke)
        }
        fun fillPoly(vararg pts: Float) {
            val path = Path()
            var i = 0
            while (i + 1 < pts.size) {
                val x = pts[i] * u
                val y = pts[i + 1] * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                i += 2
            }
            path.close()
            drawPath(path = path, color = color)
        }

        when (type) {
            EInkIconType.SHELF -> {
                rect(4f, 5f, 6.5f, 15f)
                rect(13.5f, 5f, 6.5f, 15f)
                line(7.25f, 5f, 7.25f, 20f)
                line(16.75f, 5f, 16.75f, 20f)
            }
            EInkIconType.DISCOVER -> {
                circle(12f, 12f, 8.5f)
                fillPoly(15.5f, 8.5f, 13.2f, 13.2f, 8.5f, 15.5f, 10.8f, 10.8f)
            }
            EInkIconType.MY -> {
                circle(12f, 8f, 3.4f)
                poly(5f, 20f, 5.5f, 16.2f, 8.4f, 14.2f, 15.6f, 14.2f, 18.5f, 16.2f, 19f, 20f)
            }
            EInkIconType.SEARCH -> {
                circle(11f, 11f, 6f)
                line(15.5f, 15.5f, 20f, 20f)
            }
            EInkIconType.PLUS -> {
                line(12f, 5f, 12f, 19f)
                line(5f, 12f, 19f, 12f)
            }
            EInkIconType.BACK -> {
                poly(15f, 4f, 7f, 12f, 15f, 20f)
                line(7f, 12f, 21f, 12f)
            }
            EInkIconType.TOC -> {
                line(4f, 6f, 20f, 6f)
                line(4f, 12f, 20f, 12f)
                line(4f, 18f, 15f, 18f)
            }
            EInkIconType.AUDIO -> {
                poly(4f, 10f, 8f, 10f, 13f, 6f, 13f, 18f, 8f, 14f, 4f, 14f, close = true)
                poly(16f, 9f, 18f, 12f, 16f, 15f)
                poly(19f, 6.5f, 21.5f, 12f, 19f, 17.5f)
            }
            EInkIconType.BOOKMARK -> poly(7f, 4f, 17f, 4f, 17f, 20f, 12f, 16f, 7f, 20f, close = true)
            EInkIconType.CHECK -> poly(5f, 12f, 10f, 17f, 19f, 7f)
            EInkIconType.CLOSE -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
            EInkIconType.GRID -> {
                rect(4f, 4f, 6.5f, 6.5f)
                rect(13.5f, 4f, 6.5f, 6.5f)
                rect(4f, 13.5f, 6.5f, 6.5f)
                rect(13.5f, 13.5f, 6.5f, 6.5f)
            }
            EInkIconType.LIST -> {
                line(8f, 6f, 20f, 6f)
                line(8f, 12f, 20f, 12f)
                line(8f, 18f, 20f, 18f)
                dot(4.5f, 6f, 1.2f)
                dot(4.5f, 12f, 1.2f)
                dot(4.5f, 18f, 1.2f)
            }
            EInkIconType.SORT -> {
                line(4f, 6f, 20f, 6f)
                line(4f, 12f, 15f, 12f)
                line(4f, 18f, 10f, 18f)
                line(18f, 10f, 18f, 19f)
                poly(15f, 16f, 18f, 19f, 21f, 16f)
            }
            EInkIconType.SOURCE -> {
                rect(5f, 3f, 14f, 18f)
                line(8f, 8f, 16f, 8f)
                line(8f, 12f, 16f, 12f)
                line(8f, 16f, 13f, 16f)
            }
            EInkIconType.REPLACE -> {
                line(4f, 8f, 19f, 8f)
                poly(16f, 5f, 19f, 8f, 16f, 11f)
                line(20f, 16f, 5f, 16f)
                poly(8f, 13f, 5f, 16f, 8f, 19f)
            }
            EInkIconType.RECORD -> {
                circle(12f, 12f, 8.5f)
                line(12f, 12f, 12f, 7f)
                line(12f, 12f, 16f, 14f)
            }
            EInkIconType.INFO -> {
                circle(12f, 12f, 8.5f)
                line(12f, 11f, 12f, 16f)
                line(12f, 7.5f, 12f, 8.5f)
            }
            EInkIconType.SETTINGS -> {
                line(4f, 7f, 20f, 7f)
                circle(9f, 7f, 2.2f)
                line(4f, 12f, 20f, 12f)
                circle(15f, 12f, 2.2f)
                line(4f, 17f, 20f, 17f)
                circle(8f, 17f, 2.2f)
            }
            EInkIconType.FILE -> {
                poly(6f, 3f, 14f, 3f, 18f, 7f, 18f, 21f, 6f, 21f, close = true)
                poly(14f, 3f, 14f, 7f, 18f, 7f)
            }
            EInkIconType.REFRESH -> {
                drawArc(
                    color = color,
                    startAngle = -70f,
                    sweepAngle = -285f,
                    useCenter = false,
                    topLeft = p(4f, 4f),
                    size = Size(16f * u, 16f * u),
                    style = stroke,
                )
                poly(15f, 4.5f, 20f, 4.5f, 20f, 9.5f)
            }
            EInkIconType.DELETE -> {
                line(4f, 7f, 20f, 7f)
                poly(9f, 7f, 9f, 4f, 15f, 4f, 15f, 7f)
                poly(6.5f, 7f, 8f, 20f, 16f, 20f, 17.5f, 7f)
                line(10.5f, 11f, 10.5f, 16f)
                line(13.5f, 11f, 13.5f, 16f)
            }
            EInkIconType.EDIT -> {
                poly(5f, 19f, 6.2f, 14f, 15f, 5.2f, 18.8f, 9f, 10f, 17.8f, close = true)
                line(13f, 7.2f, 16.8f, 11f)
            }
            EInkIconType.STAR -> fillPoly(
                12f, 2.5f, 14.4f, 9.6f, 21.5f, 12f, 14.4f, 14.4f,
                12f, 21.5f, 9.6f, 14.4f, 2.5f, 12f, 9.6f, 9.6f,
            )
            EInkIconType.CHEVRON_RIGHT -> poly(9f, 5f, 16f, 12f, 9f, 19f)
            EInkIconType.CHEVRON_DOWN -> poly(5f, 9f, 12f, 16f, 19f, 9f)
            EInkIconType.PLAY -> fillPoly(7f, 4.5f, 19f, 12f, 7f, 19.5f)
            EInkIconType.PAUSE -> {
                line(9f, 5f, 9f, 19f)
                line(15f, 5f, 15f, 19f)
            }
            EInkIconType.STOP -> drawRect(color = color, topLeft = p(6f, 6f), size = Size(12f * u, 12f * u))
            EInkIconType.FLIP -> {
                line(4f, 8f, 20f, 8f)
                poly(16f, 5f, 20f, 8f, 16f, 11f)
                line(20f, 16f, 4f, 16f)
                poly(8f, 13f, 4f, 16f, 8f, 19f)
            }
            EInkIconType.TEXT -> {
                poly(3f, 19f, 8f, 5f, 13f, 19f)
                line(5f, 14f, 11f, 14f)
                line(16f, 19f, 16f, 11f)
                line(16f, 14f, 20f, 14f)
                line(20f, 11f, 20f, 19f)
            }
            EInkIconType.MORE -> {
                dot(5f, 12f, 1.4f)
                dot(12f, 12f, 1.4f)
                dot(19f, 12f, 1.4f)
            }
        }
    }
}
