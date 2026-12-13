package dev.luna.worksout.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dev.luna.worksout.data.WorkoutStore
import dev.luna.worksout.model.RouteMath
import dev.luna.worksout.model.TrackPoint
import dev.luna.worksout.model.Workout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Owns the live workout, independent of the activity, so recording survives
 * rotation and the screen turning off. The foreground service only keeps the
 * process alive and shows the notification.
 */
object Tracker {
    enum class Status { IDLE, RECORDING, PAUSED }

    data class State(
        val status: Status = Status.IDLE,
        val type: String = "run",
        val gender: String = "man",
        val startedMs: Long = 0L,
        val elapsedMs: Long = 0L,
        val distanceM: Double = 0.0,
        val elevationGainM: Double = 0.0,
        val altitudeM: Double = Double.NaN,
        val speedMps: Double = 0.0,
        val maxSpeedMps: Double = 0.0,
        val accuracyM: Float = -1f,
        val provider: String = "",
        val providerEnabled: Boolean = true,
        val points: List<TrackPoint> = emptyList(),
        val waitingForGps: Boolean = true,
    ) {
        val averageSpeedMps: Double
            get() = if (elapsedMs > 0) distanceM / (elapsedMs / 1000.0) else 0.0
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var locationManager: LocationManager? = null
    private var listener: LocationListener? = null
    private var accumulatedMs = 0L
    private var segmentStartedAt = 0L
    private var lastAccepted: TrackPoint? = null

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val current = _state.value
            if (current.status != Status.RECORDING) return
            _state.value = current.copy(
                elapsedMs = accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartedAt),
            )
            handler.postDelayed(this, 1000)
        }
    }

    @SuppressLint("MissingPermission")
    fun start(context: Context, type: String, gender: String, seed: Location? = null) {
        accumulatedMs = 0
        segmentStartedAt = SystemClock.elapsedRealtime()
        val startedMs = System.currentTimeMillis()
        // A confirmed fix from the gate becomes the first point, so the route
        // and stats begin immediately rather than after another cold search.
        val seedPoint = seed?.let {
            TrackPoint(
                lat = it.latitude,
                lon = it.longitude,
                ele = if (it.hasAltitude()) it.altitude else 0.0,
                timeMs = startedMs,
            )
        }
        lastAccepted = seedPoint
        _state.value = State(
            status = Status.RECORDING,
            type = type,
            gender = gender,
            startedMs = startedMs,
            altitudeM = if (seed?.hasAltitude() == true) seed.altitude else Double.NaN,
            accuracyM = if (seed?.hasAccuracy() == true) seed.accuracy else -1f,
            points = listOfNotNull(seedPoint),
            waitingForGps = seedPoint == null,
        )
        beginUpdates(context.applicationContext)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    fun pause() {
        val current = _state.value
        if (current.status != Status.RECORDING) return
        accumulatedMs += SystemClock.elapsedRealtime() - segmentStartedAt
        handler.removeCallbacks(ticker)
        stopUpdates()
        lastAccepted = null
        _state.value = current.copy(
            status = Status.PAUSED,
            elapsedMs = accumulatedMs,
            speedMps = 0.0,
        )
    }

    fun resume(context: Context) {
        if (_state.value.status != Status.PAUSED) return
        segmentStartedAt = SystemClock.elapsedRealtime()
        lastAccepted = null
        _state.value = _state.value.copy(status = Status.RECORDING, waitingForGps = true)
        beginUpdates(context.applicationContext)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    /** Throws the current workout away without saving anything. */
    fun cancel() {
        handler.removeCallbacks(ticker)
        stopUpdates()
        lastAccepted = null
        accumulatedMs = 0
        _state.value = State()
    }

    fun finish(context: Context): Workout? {
        val current = _state.value
        if (current.status == Status.IDLE) return null
        val elapsed = if (current.status == Status.RECORDING) {
            accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartedAt)
        } else {
            current.elapsedMs
        }
        handler.removeCallbacks(ticker)
        stopUpdates()

        val workout = if (current.points.isEmpty()) {
            null
        } else {
            val id = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                .format(Date(current.startedMs)) + "-" + UUID.randomUUID().toString().take(4)
            Workout(
                id = id,
                name = defaultName(current.startedMs, current.type),
                type = current.type,
                notes = "",
                source = "phone",
                startedMs = current.startedMs,
                elapsedS = (elapsed / 1000.0).roundToLong(),
                distanceM = current.distanceM,
                elevationGainM = current.elevationGainM,
                points = current.points,
                maxSpeedMps = current.maxSpeedMps,
            )
        }

        lastAccepted = null
        accumulatedMs = 0
        _state.value = State()
        // The workout stays a draft until the user reviews it and gives it a
        // name, so it only joins the saved list once they confirm.
        workout?.let { WorkoutStore(context.applicationContext).saveDraft(it) }
        return workout
    }

    @SuppressLint("MissingPermission")
    private fun beginUpdates(context: Context) {
        stopUpdates()
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null) {
            _state.value = _state.value.copy(waitingForGps = true, provider = "", providerEnabled = false)
            return
        }
        locationManager = manager
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val gpsEnabled = manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val networkEnabled = manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        // GPS needs the fine permission; with only coarse, fall back to the
        // network provider instead of silently recording nothing.
        val provider = when {
            fine && gpsEnabled -> LocationManager.GPS_PROVIDER
            networkEnabled -> LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) {
            _state.value = _state.value.copy(waitingForGps = true, provider = "", providerEnabled = false)
            return
        }
        val newListener = LocationListener { location -> onLocation(location) }
        listener = newListener
        try {
            manager.requestLocationUpdates(provider, 1000L, 0f, newListener, Looper.getMainLooper())
            manager.getLastKnownLocation(provider)?.let { onLocation(it, cached = true) }
            _state.value = _state.value.copy(
                provider = provider,
                providerEnabled = true,
                waitingForGps = true,
            )
        } catch (_: SecurityException) {
            listener = null
            _state.value = _state.value.copy(
                waitingForGps = true,
                provider = "",
                providerEnabled = false,
            )
        }
    }

    private fun stopUpdates() {
        val manager = locationManager
        val current = listener
        if (manager != null && current != null) {
            try {
                manager.removeUpdates(current)
            } catch (_: SecurityException) {
                // Permission was revoked mid-workout; nothing to unregister.
            }
        }
        listener = null
    }

    private fun onLocation(location: Location, cached: Boolean = false) {
        val current = _state.value
        if (current.status != Status.RECORDING) return

        val accuracy = if (location.hasAccuracy()) location.accuracy else 999f
        val time = if (location.time > 0) location.time else System.currentTimeMillis()
        val point = TrackPoint(
            lat = location.latitude,
            lon = location.longitude,
            ele = if (location.hasAltitude()) location.altitude else 0.0,
            timeMs = time,
        )

        var distance = current.distanceM
        var elevation = current.elevationGainM
        var altitude = if (location.hasAltitude()) location.altitude else current.altitudeM
        var speed = current.speedMps
        var maxSpeed = current.maxSpeedMps
        var points = current.points
        var accepted = false

        val previous = lastAccepted
        if (!cached && accuracy <= 50f) {
            var append = previous == null
            if (previous != null) {
                val moved = RouteMath.distanceM(previous.lat, previous.lon, point.lat, point.lon)
                val seconds = (point.timeMs - previous.timeMs) / 1000.0
                if (seconds in 0.2..30.0) {
                    val derived = moved / seconds
                    val reported = if (location.hasSpeed() && location.speed >= 0f) {
                        location.speed.toDouble()
                    } else {
                        derived
                    }
                    speed = if (current.speedMps <= 0.0) {
                        reported
                    } else {
                        current.speedMps * 0.55 + reported * 0.45
                    }
                    maxSpeed = max(maxSpeed, speed)
                }
                if (moved >= 1.0 || point.timeMs - previous.timeMs >= 5000) {
                    distance += moved
                    if (previous.ele > 0.0 && point.ele > 0.0) {
                        val climb = point.ele - previous.ele
                        if (climb >= 1.5) elevation += climb
                    }
                    append = true
                }
            }
            if (append) {
                points = points + point
                lastAccepted = point
                accepted = true
            }
        }

        _state.value = current.copy(
            distanceM = distance,
            elevationGainM = elevation,
            altitudeM = altitude,
            speedMps = speed,
            maxSpeedMps = maxSpeed,
            accuracyM = accuracy,
            points = points,
            waitingForGps = !accepted && (accuracy > 50f || previous == null),
        )
    }

    private fun defaultName(startedMs: Long, type: String): String {
        val hour = SimpleDateFormat("H", Locale.US).format(Date(startedMs)).toInt()
        val part = when {
            hour < 5 -> "Night"
            hour < 12 -> "Morning"
            hour < 17 -> "Afternoon"
            hour < 21 -> "Evening"
            else -> "Night"
        }
        val label = when (type) {
            "ride" -> "ride"
            "walk" -> "walk"
            "hike" -> "hike"
            "drive" -> "drive"
            else -> "run"
        }
        return "$part $label"
    }
}
