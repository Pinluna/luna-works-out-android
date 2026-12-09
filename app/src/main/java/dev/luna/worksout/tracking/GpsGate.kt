package dev.luna.worksout.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Watches for a GPS fix while the home screen is visible, so the Start button
 * can stay locked until location is genuinely usable.
 *
 * It runs the fused provider (network-assisted, warm, usually a few seconds)
 * and the raw provider side by side and takes whichever produces a good fix
 * first. Nothing is recorded here; this only decides when a workout may begin.
 */
object GpsGate {
    enum class Status {
        /** Location permission has not been granted. */
        NO_PERMISSION,

        /** Only approximate location was granted; GPS needs precise. */
        NEEDS_PRECISE,

        /** Location is switched off at the system level. */
        DISABLED,

        /** Listening, but no fix at or under the required accuracy yet. */
        SEARCHING,

        /** A recent fix is good enough to start. */
        READY,
    }

    data class State(
        val status: Status = Status.NO_PERMISSION,
        /** Best recent accuracy in metres, or -1 when nothing has arrived. */
        val accuracyM: Float = -1f,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private var manager: LocationManager? = null
    private var listener: LocationListener? = null
    private var fused: FusedLocationProviderClient? = null
    private var fusedCallback: LocationCallback? = null

    private var latestAccuracy = -1f
    private var confirmedFix: Location? = null
    private var confirmedAccuracy = -1f
    private var confirmedAt = 0L

    /** Starts listening. Safe to call again when returning to the screen. */
    fun observe(context: Context) {
        release()
        val app = context.applicationContext
        running = true

        when {
            !hasFine(app) -> {
                _state.value = State(
                    if (hasCoarse(app)) Status.NEEDS_PRECISE else Status.NO_PERMISSION,
                )
                return
            }
        }

        val locationManager =
            app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        manager = locationManager
        val gpsOn = locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        val networkOn =
            locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
        if (!gpsOn && !networkOn) {
            _state.value = State(Status.DISABLED)
            return
        }

        _state.value = State(Status.SEARCHING)
        startFused(app)
        startRaw(locationManager)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    fun release() {
        running = false
        handler.removeCallbacks(ticker)
        val current = listener
        val locationManager = manager
        if (current != null && locationManager != null) {
            try {
                locationManager.removeUpdates(current)
            } catch (_: SecurityException) {
                // Permission was revoked; the registration is gone anyway.
            }
        }
        listener = null
        fusedCallback?.let { callback ->
            try {
                fused?.removeLocationUpdates(callback)
            } catch (_: SecurityException) {
                // Same as above.
            }
        }
        fusedCallback = null
        fused = null
        manager = null
        latestAccuracy = -1f
        confirmedFix = null
        confirmedAccuracy = -1f
        confirmedAt = 0L
        // Never leave a stale READY behind: the next screen shows "searching"
        // for a moment until observe() checks permissions and providers again.
        _state.value = State(Status.SEARCHING)
    }

    /** The confirmed fix to seed a new recording with, if it is still fresh. */
    fun lastFix(): Location? {
        if (confirmedAt <= 0L) return null
        val age = SystemClock.elapsedRealtime() - confirmedAt
        return confirmedFix?.takeIf { age in 0..FixRules.MAX_AGE_MS }
    }

    @SuppressLint("MissingPermission")
    private fun startFused(context: Context) {
        val client = try {
            LocationServices.getFusedLocationProviderClient(context)
        } catch (_: Throwable) {
            null
        } ?: return
        fused = client

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            1000L,
        )
            .setMinUpdateIntervalMillis(500L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let(::onFix)
            }
        }
        fusedCallback = callback

        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            // Ask for one fresh fix immediately instead of waiting a full
            // interval; this is what makes the first lock feel instant.
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location -> location?.let(::onFix) }
        } catch (_: SecurityException) {
            fusedCallback = null
            fused = null
        } catch (_: Throwable) {
            // No Play services on this device; the raw provider still works.
            fusedCallback = null
            fused = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRaw(locationManager: LocationManager?) {
        if (locationManager == null) return
        val rawListener = LocationListener { location -> onFix(location) }
        listener = rawListener
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    rawListener,
                    Looper.getMainLooper(),
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    1000L,
                    0f,
                    rawListener,
                    Looper.getMainLooper(),
                )
            }
        } catch (_: SecurityException) {
            listener = null
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            publish()
            handler.postDelayed(this, 1000L)
        }
    }

    private fun onFix(location: Location) {
        if (!running) return

        val ageMs = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) /
            1_000_000L
        val accuracy = if (location.hasAccuracy()) location.accuracy else -1f
        if (ageMs > FixRules.MAX_AGE_MS) {
            // Too old to confirm anything, but still useful as a readout until
            // a real fix arrives.
            if (confirmedAt == 0L) {
                latestAccuracy = accuracy
                publish()
            }
            return
        }

        latestAccuracy = accuracy
        if (FixRules.isConfirmed(accuracy, ageMs)) {
            confirmedFix = location
            confirmedAccuracy = accuracy
            confirmedAt = SystemClock.elapsedRealtime()
        }
        publish()
    }

    private fun publish() {
        if (!running) return
        val age = if (confirmedAt > 0L) SystemClock.elapsedRealtime() - confirmedAt else Long.MAX_VALUE
        val confirmed = confirmedFix != null && age <= FixRules.MAX_AGE_MS
        val providerOn = manager?.let { it.isProviderEnabled(LocationManager.GPS_PROVIDER) || it.isProviderEnabled(LocationManager.NETWORK_PROVIDER) } ?: true

        val status = when {
            !providerOn -> Status.DISABLED
            confirmed -> Status.READY
            else -> Status.SEARCHING
        }
        val next = State(status, if (confirmed) confirmedAccuracy else latestAccuracy)
        if (next != _state.value) _state.value = next
    }

    private fun hasFine(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    private fun hasCoarse(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
}
