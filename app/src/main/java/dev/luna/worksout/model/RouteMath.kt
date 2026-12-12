package dev.luna.worksout.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Geometry that both the recorder and the tests use. */
object RouteMath {
    private const val EARTH_RADIUS_M = 6_371_008.8
    private const val DEGREES = Math.PI / 180.0

    /** Great-circle distance in metres. */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * DEGREES
        val dLon = (lon2 - lon1) * DEGREES
        val a = sin(dLat / 2).pow(2) +
            cos(lat1 * DEGREES) * cos(lat2 * DEGREES) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Sum of uphill changes. Small wiggles are ignored so altitude noise does
     * not turn a flat run into a climb.
     */
    fun elevationGain(points: List<TrackPoint>, thresholdM: Double = 1.5): Double {
        var gain = 0.0
        var previous: Double? = null
        for (point in points) {
            if (point.ele <= 0.0) {
                // A fix without altitude breaks the chain; the next reading has
                // no trustworthy reference to climb from.
                previous = null
                continue
            }
            val last = previous
            if (last != null) {
                val delta = point.ele - last
                if (delta >= thresholdM) gain += delta
            }
            previous = point.ele
        }
        return gain
    }

    /** Cumulative distance at each point, in metres. Same length as [points]. */
    fun cumulativeDistances(points: List<TrackPoint>): List<Double> {
        if (points.isEmpty()) return emptyList()
        val out = ArrayList<Double>(points.size)
        var total = 0.0
        out += 0.0
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            total += distanceM(a.lat, a.lon, b.lat, b.lon)
            out += total
        }
        return out
    }

    /**
     * Altitude samples as (distance from start, elevation). Points without an
     * altitude reading are stored as 0, so they are skipped unless the whole
     * route sits at zero (sea level), in which case a flat line is honest.
     */
    fun altitudeProfile(points: List<TrackPoint>): List<Pair<Double, Double>> {
        val distances = cumulativeDistances(points)
        val withAltitude = points.indices.filter { points[it].ele != 0.0 }
        if (withAltitude.isEmpty()) {
            if (points.size < 2) return emptyList()
            return distances.map { it to 0.0 }
        }
        return withAltitude.map { distances[it] to points[it].ele }
    }

    data class AltitudeSummary(
        val minM: Double,
        val maxM: Double,
        val gainM: Double,
        val lossM: Double,
        val samples: Int,
    )

    fun altitudeSummary(points: List<TrackPoint>): AltitudeSummary? {
        val profile = altitudeProfile(points)
        if (profile.size < 2) return null
        var gain = 0.0
        var loss = 0.0
        for (i in 1 until profile.size) {
            val delta = profile[i].second - profile[i - 1].second
            if (delta > 0) gain += delta else loss -= delta
        }
        return AltitudeSummary(
            minM = profile.minOf { it.second },
            maxM = profile.maxOf { it.second },
            gainM = gain,
            lossM = loss,
            samples = profile.size,
        )
    }

    /**
     * The point [distanceM] metres from the start of the route, interpolated
     * between samples. Used by the journey animation.
     */
    fun positionAtDistance(
        points: List<TrackPoint>,
        distanceM: Double,
        distances: List<Double>? = null,
    ): TrackPoint? {
        if (points.isEmpty()) return null
        if (points.size == 1) return points.first()
        val table = distances?.takeIf { it.size == points.size }
            ?: cumulativeDistances(points)
        val total = table.last()
        if (total <= 0.0) return points.first()
        val target = distanceM.coerceIn(0.0, total)
        var index = table.binarySearch(target)
        if (index < 0) index = -index - 1
        index = index.coerceIn(1, points.lastIndex)
        val before = points[index - 1]
        val after = points[index]
        val span = table[index] - table[index - 1]
        val fraction = if (span > 0.0) ((target - table[index - 1]) / span) else 0.0
        return TrackPoint(
            lat = before.lat + (after.lat - before.lat) * fraction,
            lon = before.lon + (after.lon - before.lon) * fraction,
            ele = before.ele + (after.ele - before.ele) * fraction,
            timeMs = before.timeMs + ((after.timeMs - before.timeMs) * fraction).toLong(),
        )
    }

    /**
     * Peak speed implied by consecutive points. Used for older files that
     * predate the stored max and for sanity-checking a recording. Jumps that
     * would imply more than 120 m/s (432 km/h) are treated as GPS noise.
     */
    fun maxSpeedMps(points: List<TrackPoint>): Double {
        var best = 0.0
        for (i in 1 until points.size) {
            val previous = points[i - 1]
            val point = points[i]
            val seconds = (point.timeMs - previous.timeMs) / 1000.0
            if (seconds < 0.2 || seconds > 60.0) continue
            val speed = distanceM(previous.lat, previous.lon, point.lat, point.lon) / seconds
            if (speed in 0.0..120.0 && speed > best) best = speed
        }
        return best
    }

    /** Map bearing in degrees from one point to the next, for the flyover. */
    fun bearingDegrees(from: TrackPoint, to: TrackPoint): Double {
        val lat1 = from.lat * DEGREES
        val lat2 = to.lat * DEGREES
        val dLon = (to.lon - from.lon) * DEGREES
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
