package dev.luna.worksout.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.luna.worksout.export.GpxShare
import dev.luna.worksout.export.VideoExporter
import dev.luna.worksout.model.JourneyTrack
import dev.luna.worksout.model.RouteMath
import dev.luna.worksout.model.Workout
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private sealed interface VideoState {
    data class Rendering(val progress: Float) : VideoState
    data class Saved(val result: VideoExporter.Result) : VideoState
    data class Failed(val message: String) : VideoState
}

@Composable
fun DetailScreen(
    workout: Workout,
    gender: String,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    var confirmDelete by remember { mutableStateOf(false) }
    val started = Instant.ofEpochMilli(workout.startedMs).atZone(ZoneId.systemDefault())
    // Older files did not store a peak; reconstruct one from the track.
    val peakSpeed = remember(workout) {
        if (workout.maxSpeedMps > 0.0) workout.maxSpeedMps else RouteMath.maxSpeedMps(workout.points)
    }
    val altitude = remember(workout) { RouteMath.altitudeSummary(workout.points) }
    val track = remember(workout) {
        JourneyTrack(workout.points, workout.elapsedS, workout.maxSpeedMps)
    }
    var frame by remember(workout) {
        mutableStateOf(
            JourneyFrame(
                progress = 0f,
                distanceM = 0.0,
                elapsedMs = 0L,
                speedMps = track.speedAt(0f),
                elevationM = track.elevationAt(0f),
                gainM = 0.0,
                bearingDeg = 0.0,
            ),
        )
    }

    var videoState by remember { mutableStateOf<VideoState?>(null) }
    val scope = rememberCoroutineScope()
    val main = remember { Handler(Looper.getMainLooper()) }

    fun startExport() {
        if (videoState is VideoState.Rendering) return
        videoState = VideoState.Rendering(0f)
        scope.launch {
            runCatching {
                VideoExporter.export(context, workout, gender) { progress ->
                    main.post {
                        val current = videoState
                        if (current is VideoState.Rendering) {
                            videoState = VideoState.Rendering(progress.coerceIn(0f, 1f))
                        }
                    }
                }
            }.onSuccess { result ->
                videoState = VideoState.Saved(result)
            }.onFailure { error ->
                videoState = VideoState.Failed(
                    error.message?.takeIf { it.isNotBlank() } ?: "The video could not be rendered.",
                )
            }
        }
    }

    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startExport()
        } else {
            videoState = VideoState.Failed(
                "Allow storage access to save the video in Movies/Luna Works Out.",
            )
        }
    }

    fun requestExport() {
        val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            startExport()
        }
    }

    BackHandler(onBack = onBack)

    AuroraBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                        Text("‹  Back", color = Accent, fontSize = 14.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = workout.type.uppercase(locale),
                        color = TextTertiary,
                        fontSize = 10.sp,
                        letterSpacing = 1.6.sp,
                        fontFamily = LunaMono,
                    )
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActivityIcon(
                        type = workout.type,
                        gender = gender,
                        size = 62.dp,
                        framed = true,
                        contentDescription = typeLabel(workout.type),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = workout.name,
                            color = TextPrimary,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 31.sp,
                        )
                        Text(
                            text = DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm", locale)
                                .format(started),
                            color = TextTertiary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            if (workout.points.size >= 2) {
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Box(Modifier.height(452.dp)) {
                            JourneyPlayer(
                                track = track,
                                type = workout.type,
                                gender = gender,
                                modifier = Modifier.fillMaxSize(),
                                seconds = 30f,
                            ) { updated -> frame = updated }
                        }
                    }
                }

                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Speedometer(
                                valueMps = frame.speedMps,
                                type = workout.type,
                                label = "Live speed",
                                peakMps = peakSpeed,
                                modifier = Modifier.width(146.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                SectionLabel("ELEVATION · LIVE")
                                ElevationChart(
                                    points = workout.points,
                                    progress = frame.progress,
                                    height = 102.dp,
                                )
                                Row(Modifier.fillMaxWidth()) {
                                    StatTile(
                                        label = "Now",
                                        value = if (frame.elevationM > 0.0) {
                                            formatElevation(frame.elevationM)
                                        } else {
                                            "--"
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatTile(
                                        label = "Climb",
                                        value = formatElevation(frame.gainM),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("No route on this workout", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "This file has no GPS samples, so there is no map to play.",
                                color = TextTertiary,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            StatTile(
                                label = "Distance",
                                value = formatDistance(workout.distanceM),
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                label = "Time",
                                value = formatDuration(workout.elapsedS * 1000),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(Modifier.fillMaxWidth()) {
                            StatTile(
                                label = "Avg time",
                                value = formatPace(workout.averageSpeedMps),
                                unit = "/km",
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                label = "Ascent",
                                value = formatElevation(workout.elevationGainM),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(Modifier.fillMaxWidth()) {
                            StatTile(
                                label = "Max speed",
                                value = formatSpeedKmh(peakSpeed),
                                unit = "km/h",
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                label = "Track points",
                                value = workout.points.size.toString(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ElevationChart(workout.points, progress = frame.progress)
                        if (altitude != null) {
                            Row(Modifier.fillMaxWidth()) {
                                StatTile(
                                    label = "Low point",
                                    value = formatElevation(altitude.minM),
                                    modifier = Modifier.weight(1f),
                                )
                                StatTile(
                                    label = "High point",
                                    value = formatElevation(altitude.maxM),
                                    modifier = Modifier.weight(1f),
                                )
                                StatTile(
                                    label = "Descent",
                                    value = formatElevation(altitude.lossM),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            if (workout.notes.isNotBlank()) {
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SectionLabel("Notes")
                            Text(workout.notes, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { requestExport() },
                    enabled = workout.points.size >= 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF03121A),
                        disabledContainerColor = Color(0x14FFFFFF),
                        disabledContentColor = TextTertiary,
                    ),
                ) {
                    Text("Export video", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }

            item {
                Button(
                    onClick = { GpxShare.share(context, workout) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0x1FFFFFFF),
                        contentColor = TextPrimary,
                    ),
                ) {
                    Text("Export GPX", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                }
            }

            item {
                Button(
                    onClick = { confirmDelete = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0x14FF6B76),
                        contentColor = Danger,
                    ),
                ) {
                    Text("Delete workout", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                }
            }

            item {
                Text(
                    text = "Recorded on this phone · ${workout.source}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    color = TextTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                )
            }
        }
    }

    when (val state = videoState) {
        is VideoState.Rendering -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Rendering your video") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = Accent,
                            trackColor = Color(0x24FFFFFF),
                        )
                        Text(
                            "${(state.progress * 100).roundToInt()}% · 1080×1920 · 30 fps",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontFamily = LunaMono,
                        )
                        Text(
                            "Keep the app open while the frames render. The finished MP4 goes to Movies/Luna Works Out.",
                            color = TextTertiary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        is VideoState.Saved -> {
            AlertDialog(
                onDismissRequest = { videoState = null },
                title = { Text("Video saved") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.result.displayName, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "Movies/Luna Works Out",
                            color = TextTertiary,
                            fontSize = 11.sp,
                            fontFamily = LunaMono,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            VideoExporter.share(context, state.result)
                            videoState = null
                        },
                    ) { Text("Share", color = Accent) }
                },
                dismissButton = {
                    TextButton(onClick = { videoState = null }) { Text("Done", color = TextSecondary) }
                },
            )
        }

        is VideoState.Failed -> {
            AlertDialog(
                onDismissRequest = { videoState = null },
                title = { Text("Video export failed") },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = { videoState = null }) { Text("Close", color = Accent) }
                },
            )
        }

        null -> Unit
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this workout?") },
            text = { Text("The JSON file on this phone will be removed. Exported GPX copies are untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleted()
                    },
                ) { Text("Delete", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}
