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
}
