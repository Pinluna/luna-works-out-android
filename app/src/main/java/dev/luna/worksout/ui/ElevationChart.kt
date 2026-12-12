package dev.luna.worksout.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.model.RouteMath
import dev.luna.worksout.model.TrackPoint
import kotlin.math.roundToInt

/**
 * Altitude against distance: a shaded profile line with the low/high points
 * called out. Missing altitude (older recordings) renders a flat lane instead
 * of pretending to know the climb.
 */
@Composable
fun ElevationChart(
    points: List<TrackPoint>,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    height: androidx.compose.ui.unit.Dp = 132.dp,
) {
    val profile = remember(points) { RouteMath.altitudeProfile(points) }
    val summary = remember(points) { RouteMath.altitudeSummary(points) }
    val total = profile.lastOrNull()?.first ?: 0.0
    val minE = profile.minOfOrNull { it.second } ?: 0.0
    val maxE = profile.maxOfOrNull { it.second } ?: 0.0

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            SectionLabel("Elevation profile")
            Spacer(Modifier.weight(1f))
            Text(
                text = if (summary == null) "no altitude recorded"
                else "${minE.roundToInt()}–${maxE.roundToInt()} m",
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = LunaMono,
            )
        }
        if (profile.size < 2) {
            Text(
                "This recording has no altitude samples.",
                color = TextTertiary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
            )
            return@Column
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height),
        ) {
            val topPad = 8.dp.toPx()
            val bottomPad = 4.dp.toPx()
            val chartHeight = size.height - topPad - bottomPad
            val range = (maxE - minE).coerceAtLeast(1.0)
            val width = size.width

            fun x(distance: Double): Float =
                (distance / total.coerceAtLeast(1.0) * width).toFloat()

            fun y(elevation: Double): Float =
                (topPad + ((maxE - elevation) / range) * chartHeight).toFloat()

            // Horizontal grid lines.
            for (i in 0..3) {
                val gy = topPad + chartHeight * i / 3f
                drawLine(
                    color = Color(0x14FFFFFF),
                    start = Offset(0f, gy),
                    end = Offset(width, gy),
                    strokeWidth = 1f,
                )
            }

            val fill = Path().apply {
                moveTo(x(profile.first().first), y(profile.first().second))
                for (i in 1 until profile.size) {
                    lineTo(x(profile[i].first), y(profile[i].second))
                }
                lineTo(x(profile.last().first), size.height)
                lineTo(x(profile.first().first), size.height)
                close()
            }
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    listOf(Accent.copy(alpha = 0.38f), Accent.copy(alpha = 0.02f)),
                ),
            )

            val line = Path().apply {
                moveTo(x(profile.first().first), y(profile.first().second))
                for (i in 1 until profile.size) {
                    lineTo(x(profile[i].first), y(profile[i].second))
                }
            }
            drawPath(
                path = line,
                color = Accent,
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            // During playback the travelled part is bright and the rest of the
            // profile stays visible but quiet, so the graph moves with the map.
            if (progress != null) {
                val p = progress.coerceIn(0f, 1f)
                val targetDistance = total * p
                val travelled = Path()
                var headElevation = profile.first().second
                var started = false
                for (i in profile.indices) {
                    val sample = profile[i]
                    if (sample.first >= targetDistance) {
                        if (!started) {
                            travelled.moveTo(x(profile.first().first), y(profile.first().second))
                            started = true
                        }
                        // Interpolate the final segment up to the play head.
                        val before = profile[(i - 1).coerceAtLeast(0)]
                        val span = (sample.first - before.first).coerceAtLeast(0.0001)
                        val f = ((targetDistance - before.first) / span).coerceIn(0.0, 1.0)
                        headElevation = before.second + (sample.second - before.second) * f
                        travelled.lineTo(x(targetDistance), y(headElevation))
                        break
                    }
                    if (!started) {
                        travelled.moveTo(x(sample.first), y(sample.second))
                        started = true
                    } else {
                        travelled.lineTo(x(sample.first), y(sample.second))
                    }
                }
                if (!started) {
                    headElevation = profile.last().second
                }
                drawPath(
                    path = travelled,
                    color = Accent,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                val headX = x(targetDistance)
                drawLine(
                    color = Color(0x66FFFFFF),
                    start = Offset(headX, topPad),
                    end = Offset(headX, size.height - bottomPad),
                    strokeWidth = 1f,
                )
                drawCircle(
                    color = Color(0xFFF5F7FF),
                    radius = 4.dp.toPx(),
                    center = Offset(headX, y(headElevation)),
                )
                drawCircle(
                    color = Accent,
                    radius = 2.dp.toPx(),
                    center = Offset(headX, y(headElevation)),
                )
            }

            // Mark the highest point.
            val peak = profile.maxByOrNull { it.second }
            if (peak != null) {
                drawCircle(
                    color = Color(0xFFF5F7FF),
                    radius = 3.2.dp.toPx(),
                    center = Offset(x(peak.first), y(peak.second)),
                )
                drawCircle(
                    color = Accent,
                    radius = 1.6.dp.toPx(),
                    center = Offset(x(peak.first), y(peak.second)),
                )
            }
        }

        Row(Modifier.fillMaxWidth()) {
            Text(
                text = "0",
                color = TextTertiary,
                fontSize = 9.sp,
                fontFamily = LunaMono,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatDistanceShort(total),
                color = TextTertiary,
                fontSize = 9.sp,
                fontFamily = LunaMono,
            )
        }
    }
}
