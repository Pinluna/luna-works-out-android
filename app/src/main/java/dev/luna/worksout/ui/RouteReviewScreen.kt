package dev.luna.worksout.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.model.Workout

/**
 * The last step of a recording: name the workout before it is saved. The route
 * itself is shown once more and locked from here on; discarding throws the
 * recording away. Nothing reaches the workout list until the user confirms.
 */
@Composable
fun RouteReviewScreen(
    workout: Workout,
    gender: String,
    onSave: (Workout) -> Unit,
    onDiscard: () -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val focus = LocalFocusManager.current
    var name by rememberSaveable(workout.id) { mutableStateOf(workout.name) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val cleaned = Workout.cleanedName(name)
    val ready = cleaned.isNotEmpty()
    val save = {
        if (ready) {
            focus.clearFocus()
            onSave(workout.copy(name = cleaned))
        }
    }

    BackHandler { confirmDiscard = true }

    AuroraBackground {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { confirmDiscard = true },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("‹  Discard", color = Accent, fontSize = 14.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = typeLabel(workout.type).uppercase(locale),
                    color = TextTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    fontFamily = LunaMono,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                ActivityIcon(
                    type = workout.type,
                    gender = gender,
                    size = 46.dp,
                    framed = true,
                    contentDescription = typeLabel(workout.type),
                )
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Review workout",
                        color = TextPrimary,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Give it a name you'll recognise. The route is " +
                            "locked once saved.",
                        color = TextTertiary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            GlassCard(Modifier.fillMaxWidth().weight(1f)) {
                RouteMap(
                    points = workout.points,
                    modifier = Modifier.fillMaxSize(),
                    progress = 1f,
                )
            }

            GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    FieldLabel("ROUTE NAME")
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 80) name = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Name this workout", color = TextTertiary) },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        colors = fieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        StatTile(
                            label = "Distance",
                            value = formatDistanceShort(workout.distanceM),
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "Time",
                            value = formatDuration(workout.elapsedS * 1000L),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        StatTile(
                            label = if (showPace(workout.type)) "Avg pace" else "Avg speed",
                            value = if (showPace(workout.type)) {
                                formatPace(workout.averageSpeedMps)
                            } else {
                                formatSpeedKmh(workout.averageSpeedMps)
                            },
                            unit = if (showPace(workout.type)) "/km" else "km/h",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "Ascent",
                            value = formatElevation(workout.elevationGainM),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    onClick = { confirmDiscard = true },
                    modifier = Modifier
                        .weight(0.4f)
                        .height(54.dp),
                ) {
                    Text("Discard", color = Danger, fontSize = 14.sp)
                }
                Button(
                    onClick = save,
                    enabled = ready,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF03121A),
                        disabledContainerColor = Color(0x14FFFFFF),
                        disabledContentColor = TextTertiary,
                    ),
                ) {
                    Text("Save workout", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("The route and numbers will not be saved. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        onDiscard()
                    },
                ) { Text("Discard", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            },
        )
    }
}

private fun showPace(type: String): Boolean = type != "ride" && type != "drive"

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        color = TextTertiary,
        fontSize = 9.sp,
        letterSpacing = 1.4.sp,
        fontFamily = LunaMono,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = Color(0x0DFFFFFF),
    unfocusedContainerColor = Color(0x0DFFFFFF),
    focusedBorderColor = Accent.copy(alpha = 0.7f),
    unfocusedBorderColor = Color(0x26FFFFFF),
    cursorColor = Accent,
    focusedPlaceholderColor = TextTertiary,
    unfocusedPlaceholderColor = TextTertiary,
)
