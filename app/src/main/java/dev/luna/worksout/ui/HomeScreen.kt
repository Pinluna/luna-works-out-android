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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.luna.worksout.data.Profile
import dev.luna.worksout.model.Workout
import dev.luna.worksout.tracking.FixRules
import dev.luna.worksout.tracking.GpsGate
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

private data class ActivityType(val key: String, val label: String)

private val activityTypes = listOf(
    ActivityType("run", "Run"),
    ActivityType("ride", "Ride"),
    ActivityType("walk", "Walk"),
    ActivityType("hike", "Hike"),
    ActivityType("drive", "Drive"),
)

@Composable
fun HomeScreen(
    profile: Profile,
    workouts: List<Workout>,
    gps: GpsGate.State,
    onStart: (String) -> Unit,
    onOpen: (Workout) -> Unit,
    onEditProfile: () -> Unit,
) {
    var selectedType by rememberSaveable { mutableStateOf<String?>(null) }
    val weekStart = remember { startOfWeekMillis() }
    val week = workouts.filter { it.startedMs >= weekStart }
    val weekDistance = week.sumOf { it.distanceM }
    val weekSeconds = week.sumOf { it.elapsedS }

    // Watch for a usable fix only while this screen is in front, and again
    // whenever we come back from granting permission or turning location on.
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> GpsGate.observe(context)
                Lifecycle.Event.ON_PAUSE -> GpsGate.release()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            GpsGate.release()
        }
    }

    AuroraBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SectionLabel("LUNA WORKS OUT")
                        Text(
                            text = "${timeOfDayGreeting()}, ${profileFirstName(profile.name)}.",
                            color = TextPrimary,
                            fontSize = 29.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 33.sp,
                        )
                        Text(
                            text = "Recorded on this phone. Nothing is uploaded.",
                            color = TextTertiary,
                            fontSize = 12.sp,
                        )
                    }
                    ProfileButton(profile, onEditProfile)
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

            item {
                StartCard(
                    selected = selectedType,
                    gender = profile.gender,
                    gps = gps,
                    onSelect = { selectedType = it },
                    onStart = { selectedType?.let(onStart) },
                )
            }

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
                WorkoutRow(workout, profile.gender) { onOpen(workout) }
            }
        }
    }
}

@Composable
private fun StartCard(
    selected: String?,
    gender: String,
    gps: GpsGate.State,
    onSelect: (String) -> Unit,
    onStart: () -> Unit,
) {
    val ready = gps.status == GpsGate.Status.READY
    val searching = gps.status == GpsGate.Status.SEARCHING
    val label = when (gps.status) {
        GpsGate.Status.READY -> if (selected == null) "Choose an activity" else "Start recording"
        GpsGate.Status.SEARCHING -> "Waiting for GPS…"
        GpsGate.Status.NO_PERMISSION -> "Allow location"
        GpsGate.Status.NEEDS_PRECISE -> "Allow precise location"
        GpsGate.Status.DISABLED -> "Turn on location"
    }
    val canStart = when {
        searching -> false
        gps.status == GpsGate.Status.READY -> selected != null
        else -> true
    }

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

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (type in activityTypes) {
                        val active = type.key == selected
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (active) Accent.copy(alpha = 0.16f) else Color(0x0AFFFFFF),
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (active) Accent.copy(alpha = 0.65f) else Color(0x1AFFFFFF),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable { onSelect(type.key) }
                                .padding(horizontal = 3.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            ActivityIcon(
                                type = type.key,
                                gender = gender,
                                size = 48.dp,
                                contentDescription = type.label,
                            )
                            Text(
                                text = type.label,
                                color = if (active) Accent else TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }

                if (selected == null) {
                    Text(
                        "Pick an activity to unlock Start.",
                        color = TextTertiary,
                        fontSize = 10.sp,
                    )
                }

                GpsLine(gps)

                Button(
                    onClick = onStart,
                    enabled = canStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF03121A),
                        disabledContainerColor = Color(0x14FFFFFF),
                        disabledContentColor = TextTertiary,
                    ),
                ) {
                    if (ready) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun GpsLine(gps: GpsGate.State) {
    val text: String
    val color: Color
    when (gps.status) {
        GpsGate.Status.READY -> {
            text = "GPS locked · ±${gps.accuracyM.roundToInt()} m"
            color = Good
        }
        GpsGate.Status.SEARCHING -> {
            if (gps.accuracyM >= 0f) {
                text = "GPS ±${gps.accuracyM.roundToInt()} m · waiting for ±${FixRules.REQUIRED_ACCURACY_M.roundToInt()} m"
                color = Warn
            } else {
                text = "Finding satellites…"
                color = TextSecondary
            }
        }
        GpsGate.Status.DISABLED -> {
            text = "Location is off on this phone."
            color = Warn
        }
        GpsGate.Status.NEEDS_PRECISE -> {
            text = "Precise location is needed for distance."
            color = Warn
        }
        GpsGate.Status.NO_PERMISSION -> {
            text = "Location permission is needed to record."
            color = TextSecondary
        }
    }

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
        Text(text, color = color, fontSize = 11.sp)
    }
}

@Composable
private fun ProfileButton(profile: Profile, onClick: () -> Unit) {
    val initials = remember(profile.name) {
        profile.name
            .trim()
            .split(' ')
            .filter { it.isNotBlank() }
            .take(2)
            .map { it.first().uppercaseChar() }
            .joinToString("")
            .ifBlank { "?" }
    }
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x26FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun WorkoutRow(workout: Workout, gender: String, onClick: () -> Unit) {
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
            ActivityIcon(
                type = workout.type,
                gender = gender,
                size = 46.dp,
                framed = true,
                contentDescription = typeLabel(workout.type),
            )
            Spacer(Modifier.width(12.dp))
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

private fun timeOfDayGreeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

private fun profileFirstName(name: String): String =
    name.trim().substringBefore(' ').ifBlank { "there" }

private fun startOfWeekMillis(): Long =
    LocalDate.now()
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

private fun formatDate(millis: Long, locale: Locale): String =
    DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", locale)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
