package dev.luna.worksout.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.luna.worksout.data.Profile
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * First-run profile, and the same screen when editing later. Everything stays
 * on the phone; there is no account behind it.
 */
@Composable
fun ProfileScreen(
    initial: Profile?,
    onSave: (Profile) -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val locale = LocalLocale.current.platformLocale
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var gender by rememberSaveable { mutableStateOf(initial?.gender ?: "") }
    var birthDate by rememberSaveable { mutableStateOf(initial?.birthDate?.toString()) }
    var showPicker by remember { mutableStateOf(false) }

    val editing = onCancel != null
    val date = birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val age = date?.let { Period.between(it, LocalDate.now()).years } ?: -1
    val ready = Profile.cleanedName(name).isNotEmpty() && age in 0..120

    BackHandler(enabled = editing) { onCancel?.invoke() }

    AuroraBackground {
        val scroll = rememberScrollState()
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .verticalScroll(scroll)
                .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("LUNA WORKS OUT")
                Text(
                    text = if (editing) "Your profile" else "Who's running?",
                    color = TextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 36.sp,
                )
                Text(
                    text = if (editing) {
                        "Change what the app calls you."
                    } else {
                        "A local profile for your workouts — kept on this phone. " +
                            "No account, nothing uploaded."
                    },
                    color = TextTertiary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FieldLabel("NAME")
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (it.length <= 80) name = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("Your name", color = TextTertiary) },
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            colors = fieldColors(),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FieldLabel("DATE OF BIRTH")
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x0DFFFFFF))
                                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(16.dp))
                                .clickable { showPicker = true }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = date?.format(
                                            DateTimeFormatter.ofPattern("d MMMM yyyy", locale),
                                        ) ?: "Choose a date",
                                        color = if (date == null) TextTertiary else TextPrimary,
                                        fontSize = 15.sp,
                                    )
                                    if (date != null && age >= 0) {
                                        Text(
                                            text = "$age years old",
                                            color = TextTertiary,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                                Text("Change", color = Accent, fontSize = 12.sp)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FieldLabel("GENDER")
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "optional",
                                color = TextTertiary,
                                fontSize = 10.sp,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GenderChip("Woman", selected = gender == Profile.GENDER_WOMAN) {
                                gender = if (gender == Profile.GENDER_WOMAN) "" else Profile.GENDER_WOMAN
                            }
                            GenderChip("Man", selected = gender == Profile.GENDER_MAN) {
                                gender = if (gender == Profile.GENDER_MAN) "" else Profile.GENDER_MAN
                            }
                            if (gender.isNotEmpty()) {
                                TextButton(onClick = { gender = "" }) {
                                    Text("Clear", color = TextTertiary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onSave(Profile(Profile.cleanedName(name), gender, date)) },
                enabled = ready,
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
                Text(
                    text = when {
                        !editing -> "Start"
                        else -> "Save changes"
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }

            Text(
                text = if (editing) {
                    "This is only used to greet you here. It never leaves the phone."
                } else {
                    "You can change this later from the home screen."
                },
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )

            if (editing) {
                TextButton(
                    onClick = { onCancel?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Cancel", color = TextSecondary, fontSize = 13.sp)
                }
            }
        }
    }

    if (showPicker) {
        BirthDateDialog(
            initial = date,
            onDismiss = { showPicker = false },
            onPick = {
                birthDate = it.toString()
                showPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDateDialog(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    val latestMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial
            ?.atStartOfDay(ZoneOffset.UTC)
            ?.toInstant()
            ?.toEpochMilli(),
        yearRange = 1900..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                utcTimeMillis <= latestMillis

            override fun isSelectableYear(year: Int): Boolean =
                year in 1900..today.year
        },
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = Color(0xFF0C1320)),
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onPick(
                            Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate(),
                        )
                    }
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("Set date", color = Accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    ) {
        DatePicker(
            state = state,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = Color(0xFF0C1320),
                titleContentColor = TextPrimary,
                headlineContentColor = TextPrimary,
                weekdayContentColor = TextTertiary,
                subheadContentColor = TextPrimary,
                navigationContentColor = Accent,
                yearContentColor = TextPrimary,
                selectedYearContainerColor = Accent,
                selectedYearContentColor = Color(0xFF03121A),
                dayContentColor = TextPrimary,
                selectedDayContainerColor = Accent,
                selectedDayContentColor = Color(0xFF03121A),
                todayContentColor = Accent,
                todayDateBorderColor = Accent,
            ),
        )
    }
}

@Composable
private fun GenderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Accent.copy(alpha = 0.18f) else Color(0x0DFFFFFF))
            .border(
                width = 1.dp,
                color = if (selected) Accent.copy(alpha = 0.6f) else Color(0x1AFFFFFF),
                shape = RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Accent else TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        color = TextTertiary,
        fontSize = 9.sp,
        letterSpacing = 1.4.sp,
        fontFamily = LunaMono,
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
