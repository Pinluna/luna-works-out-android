package dev.luna.worksout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.model.RouteMath
import dev.luna.worksout.model.TrackPoint

/**
 * The recorded route on satellite imagery, played back like a mapped journey:
 * the line draws itself from the start, a dot travels the route, and the user
 * can pause, replay or scrub anywhere along it.
 */
@Composable
fun JourneyMap(points: List<TrackPoint>, modifier: Modifier = Modifier) {
    val totalM = remember(points) {
        RouteMath.cumulativeDistances(points).lastOrNull() ?: 0.0
    }
    // Start on the finished route; pressing play rewinds and draws it in.
    var progress by remember(points) { mutableFloatStateOf(1f) }
    var playing by remember(points) { mutableStateOf(false) }

    LaunchedEffect(playing, points) {
        if (!playing || points.size < 2) {
            if (points.size < 2) playing = false
            return@LaunchedEffect
        }
        // Long rides take a little longer to replay, but never drag.
        val seconds = (8.0 + totalM / 1000.0 * 1.6).coerceIn(8.0, 28.0).toFloat()
        var last = withFrameNanos { it }
        while (playing) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000.0).toFloat()
            last = now
            progress = (progress + dt / seconds).coerceAtMost(1f)
            if (progress >= 1f) {
                playing = false
            }
        }
    }

    val head = remember(points, progress) {
        RouteMath.positionAtDistance(points, totalM * progress)
    }

    Box(modifier) {
        if (points.size >= 2) {
            RouteMap(
                points = points,
                modifier = Modifier.fillMaxSize(),
                satellite = true,
                progress = progress,
                markerPoint = head,
                follow = playing,
                initialZoom = 15.0,
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No route was recorded", color = TextSecondary, fontSize = 12.sp)
            }
        }

        if (points.size >= 2) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xD905070C)),
                        ),
                    )
                    .padding(start = 12.dp, end = 16.dp, top = 28.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xE6FFFFFF))
                            .clickable {
                                if (playing) {
                                    playing = false
                                } else {
                                    if (progress >= 1f) progress = 0f
                                    playing = true
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playing) {
                            PauseGlyph(color = Color(0xFF0A101C), size = 18)
                        } else {
                            PlayGlyph(color = Color(0xFF0A101C), size = 18)
                        }
                    }
                    Slider(
                        value = progress,
                        onValueChange = {
                            progress = it
                            playing = false
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFF5F7FF),
                            activeTrackColor = Accent,
                            inactiveTrackColor = Color(0x33FFFFFF),
                        ),
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = if (playing) "JOURNEY" else if (progress >= 1f) "REPLAY" else "PAUSED",
                        color = Accent,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = LunaMono,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${formatDistanceShort(totalM * progress)} / ${formatDistanceShort(totalM)}",
                        color = Color(0xD9FFFFFF),
                        fontSize = 10.sp,
                        fontFamily = LunaMono,
                    )
                }
            }
        }
    }
}
