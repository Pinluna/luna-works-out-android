package dev.luna.worksout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.model.Workout
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private data class ActivityType(val key: String, val label: String)

private val activityTypes = listOf(
    ActivityType("run", "Run"),
    ActivityType("ride", "Ride"),
    ActivityType("walk", "Walk"),
    ActivityType("hike", "Hike"),
)

@Composable
fun HomeScreen(
    workouts: List<Workout>,
    onStart: (String) -> Unit,
    onOpen: (Workout) -> Unit,
) {
    var selectedType by rememberSaveable { mutableStateOf("run") }
    val weekStart = remember { startOfWeekMillis() }
    val week = workouts.filter { it.startedMs >= weekStart }
    val weekDistance = week.sumOf { it.distanceM }
    val weekSeconds = week.sumOf { it.elapsedS }

    AuroraBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionLabel("LUNA WORKS OUT")
                    Text(
                        text = "Your routes, in light.",
                        color = TextPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 34.sp,
                    )
                    Text(
                        text = "Recorded on this phone. Nothing is uploaded.",
                        color = TextTertiary,
                        fontSize = 12.sp,
                    )
                }
            }

            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SectionLabel("LAST 7 DAYS")
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            StatTile("Distance", formatDistanceShort(weekDistance))
                            StatTile("Time", formatDuration(weekSeconds * 1000))
                            StatTile("Workouts", week.size.toString())
                        }
                    }
                }
            }

            item { StartCard(selectedType, onSelect = { selectedType = it }, onStart = { onStart(selectedType) }) }

            item {
                SectionLabel("YOUR ROUTES", Modifier.padding(top = 8.dp))
            }

            if (workouts.isEmpty()) {
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Nothing recorded yet", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Start a workout and the route will appear here, on a real map.",
                                color = TextTertiary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }
                }
            }

            items(workouts, key = { it.id }) { workout ->
                WorkoutRow(workout) { onOpen(workout) }
            }
        }
    }
}

@Composable
private fun StartCard(selected: String, onSelect: (String) -> Unit, onStart: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Accent.copy(alpha = 0.16f), Color.Transparent),
                        radius = 700f,
                    ),
                ),
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionLabel("READY WHEN YOU ARE")
                    Text(
                        text = "Start a workout",
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "GPS distance, live speed, and the exact route.",
                        color = TextTertiary,
                        fontSize = 12.sp,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (type in activityTypes) {
                        val active = type.key == selected
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (active) Accent.copy(alpha = 0.18f) else Color(0x0DFFFFFF),
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (active) Accent.copy(alpha = 0.6f) else Color(0x1AFFFFFF),
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable { onSelect(type.key) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = type.label,
                                color = if (active) Accent else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }

                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF03121A),
                    ),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start recording", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun WorkoutRow(workout: Workout, onClick: () -> Unit) {
    val locale = LocalLocale.current.platformLocale
    GlassCard(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        corner = 20.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(6.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Accent),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = workout.name,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${workout.type.uppercase(locale)} · ${formatDate(workout.startedMs, locale)}",
                    color = TextTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    fontFamily = LunaMono,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatDistanceShort(workout.distanceM),
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = formatDuration(workout.elapsedS * 1000),
                    color = TextTertiary,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

private fun startOfWeekMillis(): Long =
    LocalDate.now()
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

private fun formatDate(millis: Long, locale: Locale): String =
    DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", locale)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
