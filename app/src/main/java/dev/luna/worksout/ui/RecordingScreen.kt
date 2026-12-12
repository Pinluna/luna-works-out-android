package dev.luna.worksout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.luna.worksout.model.Workout
import dev.luna.worksout.tracking.Tracker

import android.content.Intent
import android.provider.Settings

@Composable
fun RecordingScreen(
    gender: String,
    onFinished: (Workout?) -> Unit,
    onDiscarded: () -> Unit,
) {
    val state by Tracker.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    var confirmDiscard by remember { mutableStateOf(false) }

    BackHandler { confirmDiscard = true }

    val paused = state.status == Tracker.Status.PAUSED
    val km = state.distanceM / 1000.0
    val heroValue = if (state.distanceM < 1000.0) {
        String.format(locale, "%.0f", state.distanceM)
    } else {
        String.format(locale, "%.2f", km)
    }
    val heroUnit = if (state.distanceM < 1000.0) "m" else "km"

    AuroraBackground {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { confirmDiscard = true }) {
                    Text("Discard", color = TextTertiary, fontSize = 13.sp)
                }
                Spacer(Modifier.weight(1f))
                ActivityIcon(
                    type = state.type,
                    gender = gender,
                    size = 34.dp,
                    framed = true,
                    contentDescription = typeLabel(state.type),
                )
                Spacer(Modifier.width(10.dp))
                StatusPill(paused)
            }

            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                SectionLabel(if (paused) "PAUSED" else "DISTANCE")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = heroValue,
                        color = TextPrimary,
                        fontSize = 68.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-2).sp,
                    )
                    Text(
                        text = heroUnit,
                        modifier = Modifier.padding(start = 8.dp, bottom = 14.dp),
                        color = TextSecondary,
                        fontSize = 18.sp,
                    )
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            LiveStat(
                                label = "Time",
                                value = formatDuration(state.elapsedMs),
                                modifier = Modifier.weight(1f),
                            )
                            LiveStat(
                                label = "Pace",
                                value = formatPace(state.speedMps),
                                unit = "/km",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(Modifier.fillMaxWidth()) {
                            LiveStat(
                                label = "Altitude",
                                value = formatAltitude(state.altitudeM),
                                modifier = Modifier.weight(1f),
                            )
                            LiveStat(
                                label = "Ascent",
                                value = formatElevation(state.elevationGainM),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Speedometer(
                        valueMps = state.speedMps,
                        type = state.type,
                        modifier = Modifier.width(128.dp),
                    )
                }
            }

            GlassCard(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxSize()) {
                    RouteMap(
                        points = state.points,
                        modifier = Modifier.fillMaxSize(),
                        follow = true,
                        markerType = state.type,
                        gender = gender,
                    )
                    if (state.points.size < 2) {
                        Column(
                            Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "Waiting for GPS",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                "Step outside for a clear view of the sky.",
                                color = TextSecondary,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }

            GPSNotice(state, paused = paused)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (paused) {
                    Button(
                        onClick = { Tracker.resume(context) },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Color(0xFF03121A),
                        ),
                    ) {
                        Text("Resume", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                } else {
                    Button(
                        onClick = { Tracker.pause() },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0x1FFFFFFF),
                            contentColor = TextPrimary,
                        ),
                    ) {
                        PauseGlyph(color = TextPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Pause", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
                Button(
                    onClick = { onFinished(Tracker.finish(context)) },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF03121A),
                    ),
                ) {
                    StopGlyph(color = Color(0xFF03121A), size = 18)
                    Spacer(Modifier.width(8.dp))
                    Text("Finish", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("The route and numbers will be thrown away. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        Tracker.cancel()
                        onDiscarded()
                    },
                ) { Text("Discard", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep recording") }
            },
        )
    }
}

@Composable
private fun StatusPill(paused: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (paused) Color(0x1AFFC65C) else Color(0x1A54C8F2))
            .border(
                width = 1.dp,
                color = if (paused) Color(0x55FFC65C) else Color(0x5554C8F2),
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RecordDot(color = if (paused) Warn else Accent, size = 8)
        Text(
            text = if (paused) "PAUSED" else "RECORDING",
            color = if (paused) Warn else Accent,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            fontFamily = LunaMono,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LiveStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            color = TextTertiary,
            fontSize = 9.sp,
            letterSpacing = 1.4.sp,
            fontFamily = LunaMono,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (unit != null) {
                Text(
                    text = " $unit",
                    modifier = Modifier.padding(bottom = 2.dp),
                    color = TextSecondary,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun GPSNotice(state: Tracker.State, paused: Boolean) {
    if (paused) return
    val context = LocalContext.current
    if (!state.providerEnabled) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x1AFFC65C))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecordDot(color = Warn, size = 6)
            Text(
                "Location is off. Turn it on to record.",
                modifier = Modifier.weight(1f),
                color = Warn,
                fontSize = 11.sp,
            )
            TextButton(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            ) { Text("Turn on", color = Warn, fontSize = 11.sp) }
        }
        return
    }

    val accuracy = state.accuracyM
    val message = when {
        accuracy < 0f || state.points.isEmpty() -> "Searching for GPS…"
        accuracy > 25f -> "Weak GPS signal (±${accuracy.toInt()} m). Distance may be off."
        else -> return
    }
    val color = if (accuracy > 25f) Warn else TextSecondary
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x14FFFFFF))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RecordDot(color = color, size = 6)
        Text(message, color = color, fontSize = 11.sp)
    }
}
