package dev.luna.worksout.model

import java.util.Arrays
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A route prepared for playback: distances, climb, altitude profile and the
 * helpers needed to ask "where was I, how fast, which way?" at any progress.
 *
 * Everything is precomputed once. The journey player and the video exporter
 * call this every frame, so these lookups must stay allocation-light.
 */
class JourneyTrack(
    val points: List<TrackPoint>,
    val elapsedS: Long,
    storedMaxSpeedMps: Double = 0.0,
) {
    private val distances: DoubleArray =
        RouteMath.cumulativeDistances(points).toDoubleArray()

    /** Read-only distance at each track sample, for views that animate the line. */
    val distancesM: DoubleArray get() = distances

    val totalM: Double = distances.lastOrNull() ?: 0.0
    val durationMs: Long = (elapsedS * 1000L).coerceAtLeast(0L)
    val averageSpeedMps: Double =
        if (durationMs > 0) totalM / (durationMs / 1000.0) else 0.0
    val peakSpeedMps: Double =
        if (storedMaxSpeedMps > 0.0) storedMaxSpeedMps else RouteMath.maxSpeedMps(points)

    /** Climb accumulated up to each sample, with the same 1.5 m noise gate as the summary. */
    private val gains: DoubleArray = DoubleArray(points.size).also { out ->
        var gain = 0.0
        var previous: Double? = null
        for (i in points.indices) {
            val ele = points[i].ele
            if (ele <= 0.0) {
                previous = null
            } else {
                val last = previous
                if (last != null) {
                    val delta = ele - last
                    if (delta >= 1.5) gain += delta
                }
                previous = ele
            }
            out[i] = gain
        }
    }

    val totalGainM: Double = gains.lastOrNull() ?: 0.0

    /** Downsampled altitude-vs-distance profile, small enough to draw every frame. */
    val altitude: List<Pair<Double, Double>> = downsample(RouteMath.altitudeProfile(points), 360)
    val minElevationM: Double = altitude.minOfOrNull { it.second } ?: 0.0
    val maxElevationM: Double = altitude.maxOfOrNull { it.second } ?: 0.0

    /** A stable heading needs a little distance on both sides of the head. */
    private val headingWindowM: Double = (totalM / 160.0).coerceIn(8.0, 55.0)

    fun distanceAt(progress: Float): Double =
        totalM * progress.coerceIn(0f, 1f).toDouble()

    fun elapsedMsAt(progress: Float): Long =
        (durationMs * progress.coerceIn(0f, 1f).toDouble()).toLong()

    private fun indexAt(distance: Double): Int {
        if (points.isEmpty()) return 0
        if (points.size == 1) return 0
        val target = distance.coerceIn(0.0, totalM)
        var index = Arrays.binarySearch(distances, target)
        if (index < 0) index = -index - 1
        return index.coerceIn(1, points.lastIndex)
    }

    /** Linear interpolation between the two samples around [distance]. */
    fun positionAtDistance(distance: Double): TrackPoint? {
        if (points.isEmpty()) return null
        if (points.size == 1) return points.first()
        val index = indexAt(distance)
        val before = points[index - 1]
        val after = points[index]
        val span = distances[index] - distances[index - 1]
        val fraction = if (span > 0.0) {
            ((distance.coerceIn(0.0, totalM) - distances[index - 1]) / span).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        return TrackPoint(
            lat = before.lat + (after.lat - before.lat) * fraction,
            lon = before.lon + (after.lon - before.lon) * fraction,
            ele = before.ele + (after.ele - before.ele) * fraction,
            timeMs = before.timeMs + ((after.timeMs - before.timeMs) * fraction).toLong(),
        )
    }

    fun positionAt(progress: Float): TrackPoint? = positionAtDistance(distanceAt(progress))

    fun elevationAt(progress: Float): Double =
        positionAt(progress)?.ele?.takeIf { it > 0.0 } ?: 0.0

    /** Smoothed speed from the samples around the head. Falls back to the average. */
    fun speedAt(progress: Float): Double {
        if (points.size < 2) return 0.0
        val target = distanceAt(progress)
        val center = indexAt(target)
        val lo = (center - 5).coerceAtLeast(0)
        val hi = (center + 5).coerceAtMost(points.lastIndex)
        if (hi <= lo) return averageSpeedMps
        val seconds = (points[hi].timeMs - points[lo].timeMs) / 1000.0
        if (seconds < 0.4 || seconds > 90.0) return averageSpeedMps
        val metres = distances[hi] - distances[lo]
        val speed = metres / seconds
        return if (speed.isFinite()) speed.coerceIn(0.0, 120.0) else averageSpeedMps
    }

    fun gainAt(progress: Float): Double {
        if (points.size < 2) return 0.0
        val target = distanceAt(progress)
        val index = indexAt(target)
        val span = distances[index] - distances[index - 1]
        val fraction = if (span > 0.0) {
            ((target - distances[index - 1]) / span).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        return gains[index - 1] + (gains[index] - gains[index - 1]) * fraction
    }

    /**
     * Direction of travel, averaged over a short window so the map does not
     * twitch when a GPS sample wobbles. 0..360, clockwise from north.
     */
    fun bearingAt(progress: Float): Double {
        if (points.size < 2 || totalM < 1.0) return 0.0
        val target = distanceAt(progress)
        val before = positionAtDistance((target - headingWindowM).coerceAtLeast(0.0))
            ?: return 0.0
        val after = positionAtDistance((target + headingWindowM).coerceAtMost(totalM))
            ?: return 0.0
        if (RouteMath.distanceM(before.lat, before.lon, after.lat, after.lon) < 0.6) {
            return 0.0
        }
        return RouteMath.bearingDegrees(before, after)
    }

    /** Direction between two arbitrary samples, used by the exporter. */
    fun bearingBetween(from: TrackPoint, to: TrackPoint): Double {
        if (RouteMath.distanceM(from.lat, from.lon, to.lat, to.lon) < 0.01) return 0.0
        val lat1 = from.lat * PI / 180.0
        val lat2 = to.lat * PI / 180.0
        val dLon = (to.lon - from.lon) * PI / 180.0
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (atan2(y, x) * 180.0 / PI + 360.0) % 360.0
    }

    private fun downsample(profile: List<Pair<Double, Double>>, max: Int): List<Pair<Double, Double>> {
        if (profile.size <= max) return profile
        val step = (profile.size - 1).toDouble() / (max - 1)
        val out = ArrayList<Pair<Double, Double>>(max)
        for (i in 0 until max) {
            val index = (i * step).roundToInt().coerceIn(0, profile.lastIndex)
            out += profile[index]
        }
        return out
    }
}
