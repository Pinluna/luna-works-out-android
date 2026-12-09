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
import dev.luna.worksout.data.WorkoutStore
import dev.luna.worksout.model.Workout
import dev.luna.worksout.tracking.Tracker
import dev.luna.worksout.tracking.TrackingService
import dev.luna.worksout.ui.DetailScreen
import dev.luna.worksout.ui.HomeScreen
import dev.luna.worksout.ui.LunaTheme
import dev.luna.worksout.ui.RecordingScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = WorkoutStore(this)
        setContent {
            LunaTheme {
                LunaRoot(store)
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

private fun startRecording(context: Context, type: String) {
    // Tracker first: the service reads the live state when it starts up and
    // would stop itself immediately if the workout had not begun yet.
    Tracker.start(context, type)
    ContextCompat.startForegroundService(
        context,
        Intent(context, TrackingService::class.java),
    )
}

private fun stopRecordingService(context: Context) {
    context.stopService(Intent(context, TrackingService::class.java))
}

@Composable
private fun LunaRoot(store: WorkoutStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // "home" | "record" | "detail:<id>" — kept as a plain string so rotation
    // and process recreation restore the same screen without a nav library.
    var route by rememberSaveable { mutableStateOf("home") }
    var workouts by remember { mutableStateOf(store.list()) }
    var pendingType by rememberSaveable { mutableStateOf("run") }
    var permissionDenied by remember { mutableStateOf(false) }
    val trackerStatus by Tracker.state.collectAsStateWithLifecycle()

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
            startRecording(context, pendingType)
            route = "record"
        } else {
            permissionDenied = true
        }
    }

    when {
        route == "record" || (route == "home" && trackerStatus.status != Tracker.Status.IDLE) -> {
            RecordingScreen(
                onFinished = { workout: Workout? ->
                    stopRecordingService(context)
                    if (workout == null) {
                        Toast.makeText(
                            context,
                            "No GPS points were recorded — nothing saved",
                            Toast.LENGTH_LONG,
                        ).show()
                    } else {
                        Toast.makeText(context, "Saved ${workout.name}", Toast.LENGTH_SHORT).show()
                    }
                    workouts = store.list()
                    route = workout?.let { "detail:${it.id}" } ?: "home"
                },
                onDiscarded = {
                    stopRecordingService(context)
                    route = "home"
                },
            )
        }

        route.startsWith("detail:") -> {
            val id = route.removePrefix("detail:")
            val workout = workouts.find { it.id == id } ?: store.find(id)
            if (workout == null) {
                LaunchedEffect(Unit) { route = "home" }
            } else {
                DetailScreen(
                    workout = workout,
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
                workouts = workouts,
                onStart = { type ->
                    pendingType = type
                    if (hasLocationPermission(context)) {
                        startRecording(context, type)
                        route = "record"
                    } else {
                        val permissions = mutableListOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissions += Manifest.permission.POST_NOTIFICATIONS
                        }
                        permissionLauncher.launch(permissions.toTypedArray())
                    }
                },
                onOpen = { workout -> route = "detail:${workout.id}" },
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
                        "phone's location. Nothing is uploaded. Grant location access in " +
                        "Settings to start a workout.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionDenied = false
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                "package:${context.packageName}".toUri(),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                ) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = { permissionDenied = false }) { Text("Not now") }
            },
        )
    }
}
