package dev.luna.worksout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.model.JourneyTrack

/** One frame of the journey, shared by the player, the live stats and the video. */
data class JourneyFrame(
    val progress: Float,
    val distanceM: Double,
    val elapsedMs: Long,
    val speedMps: Double,
    val elevationM: Double,
    val gainM: Double,
    val bearingDeg: Double,
)

/**
 * The animated journey: satellite map, heading-up rotation, upright activity
 * marker, live floating summary and a scrubber. The map turns to the direction
 * of travel so the route always reads forwards; the compass pill switches back
 * to the familiar north-up view.
 */
@Composable
fun JourneyPlayer(
    track: JourneyTrack,
    type: String,
    gender: String,
    modifier: Modifier = Modifier,
    seconds: Float = 30f,
    onFrame: (JourneyFrame) -> Unit = {},
) {
    var progress by remember(track) { mutableFloatStateOf(0f) }
    var playing by remember(track) { mutableStateOf(false) }
    var headingUp by remember(track) { mutableStateOf(true) }
    var heading by remember(track) { mutableFloatStateOf(track.bearingAt(0f).toFloat()) }

    val frame = JourneyFrame(
        progress = progress,
        distanceM = track.distanceAt(progress),
        elapsedMs = track.elapsedMsAt(progress),
        speedMps = track.speedAt(progress),
        elevationM = track.elevationAt(progress),
        gainM = track.gainAt(progress),
        bearingDeg = heading.toDouble(),
    )
    LaunchedEffect(frame) { onFrame(frame) }

    LaunchedEffect(playing, track, seconds) {
        if (!playing || track.totalM <= 0.0) {
            if (track.totalM <= 0.0) playing = false
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (playing) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.12f)
            last = now
            progress = (progress + dt / seconds.coerceAtLeast(4f)).coerceAtMost(1f)
            val target = track.bearingAt(progress).toFloat()
            heading = smoothHeading(heading, target, (dt * 6.5f).coerceIn(0.02f, 1f))
            if (progress >= 1f) playing = false
        }
    }

    val head = remember(track, progress) { track.positionAt(progress) }
    val paceMode = type != "ride" && type != "drive"
    // Long routes need a wider follow camera, or every frame feels like a jump.
    val followZoom = remember(track) {
        when {
            track.totalM >= 20_000 -> 12.5
            track.totalM >= 10_000 -> 13.5
            track.totalM >= 5_000 -> 14.5
            track.totalM >= 2_000 -> 15.5
            else -> 16.6
        }
    }

    Box(modifier) {
        RouteMap(
            points = track.points,
            modifier = Modifier.fillMaxSize(),
            satellite = true,
            progress = progress,
            markerPoint = head,
            markerType = type,
            gender = gender,
            mapBearing = heading.toDouble(),
            headingUp = headingUp,
            centerMarker = playing || headingUp,
            follow = playing,
            initialZoom = followZoom,
            precomputedDistances = track.distancesM,
            attributionPaddingBottom = 62.dp,
        )

        // Floating live summary. It sits above the map so a glance gives the
        // current numbers rather than the finished totals.
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xE605080E), Color(0x0005080E)),
                    ),
                )
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (playing) "LIVE JOURNEY" else if (progress >= 1f) "JOURNEY COMPLETE" else "JOURNEY",
                    color = Accent,
                    fontSize = 9.sp,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LunaMono,
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x99070C15))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
                        .clickable { headingUp = !headingUp }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (headingUp) "HEADING UP" else "NORTH UP",
                        color = if (headingUp) Accent else TextSecondary,
                        fontSize = 9.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = LunaMono,
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xB3070C15))
                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        FloatStat(
                            label = "Distance",
                            value = formatDistanceShort(frame.distanceM),
                            modifier = Modifier.weight(1f),
                        )
                        FloatStat(
                            label = "Time",
                            value = formatDuration(frame.elapsedMs),
                            modifier = Modifier.weight(1f),
                        )
                        FloatStat(
                            label = if (paceMode) "Pace" else "Speed",
                            value = if (paceMode) formatPace(frame.speedMps) else formatSpeedKmh(frame.speedMps),
                            unit = if (paceMode) "/km" else "km/h",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth()) {
                        FloatStat(
                            label = "Speed",
                            value = formatSpeedKmh(frame.speedMps),
                            unit = "km/h",
                            modifier = Modifier.weight(1f),
                        )
                        FloatStat(
                            label = "Climb",
                            value = formatElevation(frame.gainM),
                            modifier = Modifier.weight(1f),
                        )
                        FloatStat(
                            label = "Altitude",
                            value = if (frame.elevationM > 0.0) formatElevation(frame.elevationM) else "--",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Playback bar.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x0005080E), Color(0xED05080E)),
                    ),
                )
                .padding(start = 12.dp, end = 16.dp, top = 30.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xE6FFFFFF))
                        .clickable {
                            if (playing) {
                                playing = false
                            } else {
                                if (progress >= 1f) {
                                    progress = 0f
                                    heading = track.bearingAt(0f).toFloat()
                                }
                                playing = true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (playing) {
                        PauseGlyph(color = Color(0xFF0A101C), size = 19)
                    } else if (progress >= 1f) {
                        ReplayGlyph(color = Color(0xFF0A101C), size = 19)
                    } else {
                        PlayGlyph(color = Color(0xFF0A101C), size = 19)
                    }
                }
                Slider(
                    value = progress,
                    onValueChange = {
                        progress = it
                        heading = track.bearingAt(it).toFloat()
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
                    text = when {
                        playing -> "PLAYING"
                        progress >= 1f -> "REPLAY"
                        progress <= 0f -> "READY"
                        else -> "PAUSED"
                    },
                    color = Accent,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LunaMono,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${formatDuration(frame.elapsedMs)} / ${formatDuration(track.durationMs)}",
                    color = Color(0xD9FFFFFF),
                    fontSize = 10.sp,
                    fontFamily = LunaMono,
                )
            }
        }
    }
}

@Composable
private fun FloatStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label.uppercase(),
            color = Color(0x80FFFFFF),
            fontSize = 8.sp,
            letterSpacing = 1.2.sp,
            fontFamily = LunaMono,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = Color(0xFFF5F7FF),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Start,
                maxLines = 1,
            )
            if (unit != null) {
                Text(
                    text = " $unit",
                    modifier = Modifier.padding(bottom = 2.dp),
                    color = Color(0x99FFFFFF),
                    fontSize = 8.sp,
                )
            }
        }
    }
}

/** Shortest-path interpolation so 359° → 1° does not spin the map around. */
private fun smoothHeading(current: Float, target: Float, fraction: Float): Float {
    var delta = (target - current) % 360f
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return (current + delta * fraction + 360f) % 360f
}
