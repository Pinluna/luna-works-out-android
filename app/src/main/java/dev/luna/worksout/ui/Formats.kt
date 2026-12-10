package dev.luna.worksout.ui

import java.util.Locale
import kotlin.math.roundToInt

fun formatDistance(meters: Double): String = if (meters < 1000.0) {
    String.format(Locale.getDefault(), "%.0f m", meters)
} else {
    String.format(Locale.getDefault(), "%.2f km", meters / 1000.0)
}

fun formatDistanceShort(meters: Double): String = if (meters < 1000.0) {
    String.format(Locale.getDefault(), "%.0f m", meters)
} else {
    String.format(Locale.getDefault(), "%.1f km", meters / 1000.0)
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatSpeedKmh(metersPerSecond: Double): String =
    String.format(Locale.getDefault(), "%.1f", metersPerSecond * 3.6)

/** Minutes per kilometre, as runners read it. */
fun formatPace(metersPerSecond: Double): String {
    if (metersPerSecond <= 0.2) return "--:--"
    val secondsPerKm = (1000.0 / metersPerSecond).roundToInt()
    return String.format(Locale.US, "%d:%02d", secondsPerKm / 60, secondsPerKm % 60)
}

fun formatElevation(meters: Double): String =
    String.format(Locale.getDefault(), "%.0f m", meters)

fun formatAltitude(meters: Double?): String =
    if (meters == null || meters.isNaN()) "--" else String.format(Locale.getDefault(), "%.0f m", meters)

/** The top of the speedometer, by activity type. */
fun speedLimitKmh(type: String): Int = when (type) {
    "ride" -> 40
    "drive" -> 300
    else -> 20 // run, walk, hike
}

fun typeLabel(type: String): String = when (type) {
    "ride" -> "Ride"
    "walk" -> "Walk"
    "hike" -> "Hike"
    "drive" -> "Drive"
    else -> "Run"
}
