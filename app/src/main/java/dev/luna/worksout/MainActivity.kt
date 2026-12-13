package dev.luna.worksout

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.luna.worksout.data.ProfileStore
import dev.luna.worksout.data.WorkoutStore
import dev.luna.worksout.model.Workout
import dev.luna.worksout.tracking.GpsGate
import dev.luna.worksout.tracking.Tracker
import dev.luna.worksout.tracking.TrackingService
import dev.luna.worksout.ui.DetailScreen
import dev.luna.worksout.ui.HomeScreen
import dev.luna.worksout.ui.LunaTheme
import dev.luna.worksout.ui.ProfileScreen
import dev.luna.worksout.ui.RecordingScreen
import dev.luna.worksout.ui.RouteReviewScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = WorkoutStore(this)
        val profileStore = ProfileStore(this)
        setContent {
            LunaTheme {
                LunaRoot(store, profileStore)
            }
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

private fun startRecording(context: Context, type: String, gender: String) {
    // Tracker first: the service reads the live state when it starts up and
    // would stop itself immediately if the workout had not begun yet.
    // The confirmed fix seeds the route so recording begins with a real point
    // instead of another cold search.
    Tracker.start(context, type, gender, GpsGate.lastFix())
    ContextCompat.startForegroundService(
        context,
        Intent(context, TrackingService::class.java),
    )
}

private fun stopRecordingService(context: Context) {
    context.stopService(Intent(context, TrackingService::class.java))
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private fun openLocationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
private fun LunaRoot(store: WorkoutStore, profileStore: ProfileStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // "home" | "record" | "detail:<id>" — kept as a plain string so rotation
    // and process recreation restore the same screen without a nav library.
    var route by rememberSaveable { mutableStateOf("home") }
    var workouts by remember { mutableStateOf(store.list()) }
    // A finished recording is written as a draft, then reviewed and named
    // before it joins the saved workouts.
    var draft by remember { mutableStateOf(store.draft()) }
    var permissionDenied by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf(profileStore.load()) }
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    val trackerState by Tracker.state.collectAsStateWithLifecycle()
    val gps by GpsGate.state.collectAsStateWithLifecycle()

    LaunchedEffect(route) {
        if (route == "home") workouts = store.list()
    }

    // A process death during recording leaves the saved route behind but not
    // the in-memory tracker, so drop back to the home screen.
    LaunchedEffect(Unit) {
        if (route == "record" && Tracker.state.value.status == Tracker.Status.IDLE) {
            route = "home"
        }
    }

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission(context)
        if (granted) {
            // Start is not automatic: the home screen waits for a confirmed
            // fix at or under 10 m before it unlocks.
            GpsGate.observe(context)
        } else {
            permissionDenied = true
        }
    }

    fun requestLocationPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    when {
        profile == null || !profile!!.hasActivityGender -> ProfileScreen(
            initial = profile,
            onSave = { saved ->
                profileStore.save(saved)
                profile = saved
            },
        )

        editingProfile -> ProfileScreen(
            initial = profile!!,
            onSave = { saved ->
                profileStore.save(saved)
                profile = saved
                editingProfile = false
            },
            onCancel = { editingProfile = false },
        )

        route == "record" || (route == "home" && trackerState.status != Tracker.Status.IDLE) -> {
            RecordingScreen(
                gender = profile!!.gender,
                onFinished = { workout: Workout? ->
                    stopRecordingService(context)
                    if (workout == null) {
                        Toast.makeText(
                            context,
                            "No GPS points were recorded — nothing saved",
                            Toast.LENGTH_LONG,
                        ).show()
                        route = "home"
                    } else {
                        // The route gets one review pass. Saving is what makes
                        // the workout real; until then it stays a draft.
                        draft = workout
                        route = "review"
                    }
                },
                onDiscarded = {
                    stopRecordingService(context)
                    route = "home"
                },
            )
        }

        route == "review" ||
            (route == "home" && draft != null && trackerState.status == Tracker.Status.IDLE) -> {
            val pending = draft
            if (pending == null) {
                LaunchedEffect(Unit) { route = "home" }
            } else {
                RouteReviewScreen(
                    workout = pending,
                    gender = profile!!.gender,
                    onSave = { edited ->
                        store.save(edited)
                        store.deleteDraft(edited.id)
                        draft = null
                        workouts = store.list()
                        Toast.makeText(context, "Saved ${edited.name}", Toast.LENGTH_SHORT).show()
                        route = "detail:${edited.id}"
                    },
                    onDiscard = {
                        store.deleteDraft(pending.id)
                        draft = null
                        route = "home"
                    },
                )
            }
        }

        route.startsWith("detail:") -> {
            val id = route.removePrefix("detail:")
            val workout = workouts.find { it.id == id } ?: store.find(id)
            if (workout == null) {
                LaunchedEffect(Unit) { route = "home" }
            } else {
                DetailScreen(
                    workout = workout,
                    gender = profile!!.gender,
                    onBack = { route = "home" },
                    onDeleted = {
                        store.delete(workout.id)
                        workouts = store.list()
                        route = "home"
                    },
                )
            }
        }

        else -> {
            HomeScreen(
                profile = profile!!,
                workouts = workouts,
                gps = gps,
                onStart = { type ->
                    when (gps.status) {
                        GpsGate.Status.READY -> {
                            startRecording(context, type, profile!!.gender)
                            route = "record"
                        }
                        GpsGate.Status.NO_PERMISSION -> requestLocationPermissions()
                        GpsGate.Status.NEEDS_PRECISE -> openAppSettings(context)
                        GpsGate.Status.DISABLED -> openLocationSettings(context)
                        GpsGate.Status.SEARCHING -> Unit
                    }
                },
                onOpen = { workout -> route = "detail:${workout.id}" },
                onEditProfile = { editingProfile = true },
            )
        }
    }

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            title = { Text("Location is needed") },
            text = {
                Text(
                    "Luna Works Out records distance, speed, and the route from your " +
                        "phone's location. Nothing is uploaded. Grant precise location " +
                        "access in Settings to start a workout.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionDenied = false
                        openAppSettings(context)
                    },
                ) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = { permissionDenied = false }) { Text("Not now") }
            },
        )
    }
}
