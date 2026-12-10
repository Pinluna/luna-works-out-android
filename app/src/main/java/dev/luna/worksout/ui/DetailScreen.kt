package dev.luna.worksout.ui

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.export.GpxShare
import dev.luna.worksout.model.RouteMath
import dev.luna.worksout.model.Workout
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DetailScreen(
    workout: Workout,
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = workout.name,
                        color = TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 32.sp,
                    )
                    Text(
                        text = DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm", locale)
                            .format(started),
                        color = TextTertiary,
                        fontSize = 12.sp,
                    )
                }
            }

            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Box(Modifier.height(320.dp)) {
                        JourneyMap(
                            points = workout.points,
                            modifier = Modifier.fillMaxSize(),
                        )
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
                        Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Speedometer(
                            valueMps = workout.averageSpeedMps,
                            type = workout.type,
                            label = "Average speed",
                            peakMps = peakSpeed,
                            modifier = Modifier.width(236.dp),
                        )
                    }
                }
            }

            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ElevationChart(workout.points)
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
                    onClick = { GpxShare.share(context, workout) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF03121A),
                    ),
                ) {
                    Text("Export GPX", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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
