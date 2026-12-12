package dev.luna.worksout.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A semicircular speed dial. The arc runs green -> amber -> red as speed
 * rises, the needle marks today's value and a thin white tick can mark the
 * peak (detail view).
 *
 * The scale tops out at 20 km/h for a run, walk or hike, 40 km/h for a ride
 * and 300 km/h for a drive.
 */
@Composable
fun Speedometer(
    valueMps: Double,
    type: String,
    modifier: Modifier = Modifier,
    label: String = "Speed",
    peakMps: Double? = null,
) {
    val limit = speedLimitKmh(type)
    val valueKmh = (valueMps * 3.6).coerceAtLeast(0.0)
    val fraction = (valueKmh / limit).toFloat().coerceIn(0f, 1f)
    val peakKmh = peakMps?.let { (it * 3.6).coerceAtLeast(0.0) }
    val peakFraction = peakKmh?.let { (it / limit).toFloat().coerceIn(0f, 1f) }
    val divisions = speedScaleDivisions(limit)
    val activeTick = (fraction * divisions).roundToInt()

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label.uppercase(),
            color = TextTertiary,
            fontSize = 9.sp,
            letterSpacing = 1.4.sp,
            fontFamily = LunaMono,
        )
        val labelPaint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.85f)
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            val stroke = size.width * 0.05f
            val radius = min(size.width / 2f - stroke, size.height - stroke * 1.4f)
            val center = Offset(size.width / 2f, size.height - stroke * 0.5f)
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
            val startAngle = 180f
            val sweep = 180f

            // Unfilled track.
            drawArc(
                color = Color(0x1AFFFFFF),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )

            // Filled arc, coloured by speed. Small segments keep the colour
            // accurate along the dial.
            val segments = 80
            for (i in 0 until segments) {
                val t0 = i / segments.toFloat()
                if (t0 >= fraction) break
                val t1 = min((i + 1) / segments.toFloat(), fraction)
                drawArc(
                    color = gaugeColor((t0 + t1) / 2f),
                    startAngle = startAngle + sweep * t0,
                    sweepAngle = sweep * (t1 - t0) + 0.8f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt),
                )
            }

            // Minor ticks every fifth of a division, major ticks at each
            // labelled speed.
            val minorTicks = divisions * 5
            for (tick in 0..minorTicks) {
                val major = tick % 5 == 0
                val angle = Math.toRadians(180.0 + 180.0 * (tick.toDouble() / minorTicks))
                val outer = radius - stroke * 0.55f
                val inner = radius - stroke * if (major) 1.85f else 1.55f
                drawLine(
                    color = if (major) Color(0x59FFFFFF) else Color(0x26FFFFFF),
                    start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                    end = Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer),
                    strokeWidth = if (major) stroke * 0.22f else stroke * 0.12f,
                    cap = StrokeCap.Round,
                )
            }

            // Speed scale. Every label is dim until the needle reaches its
            // mark, then it glows in the theme accent.
            labelPaint.textSize = 8.5.sp.toPx()
            val labelRadius = radius - stroke * 3.05f
            val metrics = labelPaint.fontMetrics
            for (tick in 0..divisions) {
                val angle = Math.toRadians(180.0 + 180.0 * (tick.toDouble() / divisions))
                val text = (limit.toDouble() * tick / divisions).roundToInt().toString()
                val x = center.x + cos(angle).toFloat() * labelRadius
                val baseline = center.y + sin(angle).toFloat() * labelRadius -
                    (metrics.ascent + metrics.descent) / 2f
                if (tick == activeTick) {
                    labelPaint.clearShadowLayer()
                    labelPaint.color = Accent.copy(alpha = 0.62f).toArgb()
                    labelPaint.setShadowLayer(stroke * 1.15f, 0f, 0f, Accent.toArgb())
                    drawContext.canvas.nativeCanvas.drawText(text, x, baseline, labelPaint)
                    labelPaint.clearShadowLayer()
                    labelPaint.color = Color(0xFFDDF7FF).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(text, x, baseline, labelPaint)
                } else {
                    labelPaint.clearShadowLayer()
                    labelPaint.color = Color(0x66FFFFFF).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(text, x, baseline, labelPaint)
                }
            }

            // Peak tick (detail view).
            if (peakFraction != null && peakFraction > 0.015f) {
                val angle = Math.toRadians(180.0 + 180.0 * peakFraction)
                val inner = radius - stroke * 2.3f
                val outer = radius + stroke * 0.1f
                drawLine(
                    color = Color(0xE6FFFFFF),
                    start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                    end = Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round,
                )
            }

            // Needle, kept inside the speed labels.
            val angle = Math.toRadians(180.0 + 180.0 * fraction)
            val length = radius - stroke * 4.15f
            drawLine(
                color = Color(0xF2FFFFFF),
                start = center,
                end = Offset(center.x + cos(angle).toFloat() * length, center.y + sin(angle).toFloat() * length),
                strokeWidth = stroke * 0.26f,
                cap = StrokeCap.Round,
            )
            drawCircle(color = Color(0xFF1A2233), radius = stroke * 0.75f, center = center)
            drawCircle(color = Color(0xFFF5F7FF), radius = stroke * 0.36f, center = center)
        }

        Text(
            text = valueKmh.roundToInt().toString(),
            color = TextPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(
                shadow = Shadow(
                    color = Accent.copy(alpha = 0.62f),
                    blurRadius = 14f,
                ),
            ),
        )
        Text(text = "km/h", color = TextSecondary, fontSize = 11.sp)
        if (peakKmh != null && peakKmh > 0.5) {
            Text(
                text = "max ${peakKmh.roundToInt()} km/h",
                color = TextSecondary,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

/** How many labelled intervals fit comfortably on the half dial. */
private fun speedScaleDivisions(limitKmh: Int): Int = if (limitKmh > 40) 6 else 4

/** Green at rest, lime, amber, orange, red at the top of the dial. */
private fun gaugeColor(t: Float): Color {
    val stops = listOf(
        0.00f to Triple(0x4B, 0xE3, 0x8A),
        0.35f to Triple(0x8B, 0xE3, 0x5A),
        0.55f to Triple(0xFF, 0xD1, 0x5C),
        0.75f to Triple(0xFF, 0x8A, 0x4A),
        1.00f to Triple(0xFF, 0x4D, 0x5E),
    )
    val clamped = t.coerceIn(0f, 1f)
    for (i in 0 until stops.lastIndex) {
        val (t0, c0) = stops[i]
        val (t1, c1) = stops[i + 1]
        if (clamped <= t1 || i == stops.lastIndex - 1) {
            val f = ((clamped - t0) / (t1 - t0)).coerceIn(0f, 1f)
            fun lerp(a: Int, b: Int) = (a + (b - a) * f).roundToInt()
            return Color(lerp(c0.first, c1.first), lerp(c0.second, c1.second), lerp(c0.third, c1.third))
        }
    }
    return Color(0xFFFF4D5E)
}
