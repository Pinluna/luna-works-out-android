package dev.luna.worksout.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Hand-drawn transport controls, so the app does not pull in the icon set. */
@Composable
fun PauseGlyph(color: Color, modifier: Modifier = Modifier, size: Int = 20) {
    Canvas(modifier.size(size.dp)) {
        val barWidth = this.size.width * 0.26f
        val barHeight = this.size.height * 0.66f
        val top = (this.size.height - barHeight) / 2f
        val radius = CornerRadius(barWidth * 0.3f)
        drawRoundRect(
            color = color,
            topLeft = Offset(this.size.width * 0.16f, top),
            size = Size(barWidth, barHeight),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(this.size.width * 0.58f, top),
            size = Size(barWidth, barHeight),
            cornerRadius = radius,
        )
    }
}

@Composable
fun StopGlyph(color: Color, modifier: Modifier = Modifier, size: Int = 20) {
    Canvas(modifier.size(size.dp)) {
        val side = this.size.width * 0.62f
        val topLeft = (this.size.width - side) / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(topLeft, topLeft),
            size = Size(side, side),
            cornerRadius = CornerRadius(side * 0.22f),
        )
    }
}

@Composable
fun PlayGlyph(color: Color, modifier: Modifier = Modifier, size: Int = 20) {
    Canvas(modifier.size(size.dp)) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(this@Canvas.size.width * 0.26f, this@Canvas.size.height * 0.14f)
            lineTo(this@Canvas.size.width * 0.86f, this@Canvas.size.height * 0.5f)
            lineTo(this@Canvas.size.width * 0.26f, this@Canvas.size.height * 0.86f)
            close()
        }
        drawPath(path, color = color)
    }
}

@Composable
fun RecordDot(color: Color, modifier: Modifier = Modifier, size: Int = 10) {
    Canvas(modifier.size(size.dp)) {
        drawCircle(color = color, radius = this.size.minDimension / 2f)
    }
}

@Composable
fun ReplayGlyph(color: Color, modifier: Modifier = Modifier, size: Int = 20) {
    Canvas(modifier.size(size.dp)) {
        val stroke = this.size.width * 0.11f
        val pad = stroke
        drawArc(
            color = color,
            startAngle = -50f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(pad, pad),
            size = Size(this.size.width - pad * 2, this.size.height - pad * 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            ),
        )
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(this@Canvas.size.width * 0.50f, this@Canvas.size.height * 0.02f)
            lineTo(this@Canvas.size.width * 0.50f, this@Canvas.size.height * 0.36f)
            lineTo(this@Canvas.size.width * 0.20f, this@Canvas.size.height * 0.19f)
            close()
        }
        drawPath(path, color = color)
    }
}
