package dev.luna.worksout.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMathTest {
    @Test
    fun distanceMatchesKnownCityPair() {
        // Amsterdam Centraal to Utrecht Centraal is about 35.6 km as the crow flies.
        val meters = RouteMath.distanceM(52.3791, 4.9003, 52.0894, 5.1100)
        assertTrue("was $meters", meters in 34_000.0..37_000.0)
    }

    @Test
    fun distanceOfZeroForSamePoint() {
        assertEquals(0.0, RouteMath.distanceM(52.0, 4.0, 52.0, 4.0), 1e-9)
    }

    @Test
    fun shortHopIsAboutFiftyMetres() {
        // 0.00045 degrees of latitude is roughly 50 m.
        val meters = RouteMath.distanceM(52.0, 4.0, 52.00045, 4.0)
        assertEquals(50.0, meters, 1.0)
    }

    @Test
    fun elevationGainSkipsDescentsAndNoise() {
        val points = listOf(
            TrackPoint(52.0, 4.0, 10.0, 0),
            TrackPoint(52.0, 4.0, 10.4, 1_000),
            TrackPoint(52.0, 4.0, 13.0, 2_000),
            TrackPoint(52.0, 4.0, 8.0, 3_000),
            TrackPoint(52.0, 4.0, 12.0, 4_000),
        )
        // 10.4 is under the 1.5 m threshold, 13.0 adds 2.6 m, 8.0 is a
        // descent, 12.0 adds 4 m.
        assertEquals(6.6, RouteMath.elevationGain(points), 1e-9)
    }

    @Test
    fun elevationGainIgnoresMissingAltitude() {
        val points = listOf(
            TrackPoint(52.0, 4.0, 20.0, 0),
            TrackPoint(52.0, 4.0, 0.0, 1_000),
            TrackPoint(52.0, 4.0, 25.0, 2_000),
        )
        assertEquals(0.0, RouteMath.elevationGain(points), 1e-9)
    }

    @Test
    fun elevationGainNeedsTwoPoints() {
        assertEquals(0.0, RouteMath.elevationGain(emptyList()), 1e-9)
        assertEquals(
            0.0,
            RouteMath.elevationGain(listOf(TrackPoint(52.0, 4.0, 30.0, 0))),
            1e-9,
        )
    }

    @Test
    fun cumulativeDistancesGrowAlongTheRoute() {
        val points = listOf(
            TrackPoint(52.0, 4.0, 0.0, 0),
            TrackPoint(52.001, 4.0, 0.0, 1_000),
            TrackPoint(52.002, 4.0, 0.0, 2_000),
        )
        val distances = RouteMath.cumulativeDistances(points)
        assertEquals(0.0, distances[0], 1e-9)
        assertEquals(111.2, distances[1], 2.0)
        assertEquals(222.4, distances[2], 3.0)
    }

    @Test
    fun altitudeSummarySplitsClimbAndDescent() {
        val points = listOf(
            TrackPoint(52.0, 4.0, 10.0, 0),
            TrackPoint(52.001, 4.0, 25.0, 1_000),
            TrackPoint(52.002, 4.0, 15.0, 2_000),
            TrackPoint(52.003, 4.0, 30.0, 3_000),
        )
        val summary = RouteMath.altitudeSummary(points)!!
        assertEquals(10.0, summary.minM, 1e-9)
        assertEquals(30.0, summary.maxM, 1e-9)
        assertEquals(30.0, summary.gainM, 1e-9)
        assertEquals(10.0, summary.lossM, 1e-9)
        assertEquals(4, summary.samples)
    }

    @Test
    fun altitudeSummaryNeedsSamples() {
        assertEquals(null, RouteMath.altitudeSummary(emptyList()))
        assertEquals(
            null,
            RouteMath.altitudeSummary(listOf(TrackPoint(52.0, 4.0, 12.0, 0))),
        )
    }

    @Test
    fun positionAtDistanceInterpolates() {
        val points = listOf(
            TrackPoint(52.0, 4.0, 10.0, 0),
            TrackPoint(52.002, 4.0, 20.0, 2_000),
        )
        val middle = RouteMath.positionAtDistance(points, RouteMath.cumulativeDistances(points).last() / 2)!!
        assertEquals(52.001, middle.lat, 1e-6)
        assertEquals(4.0, middle.lon, 1e-9)
        assertEquals(15.0, middle.ele, 1e-6)
        assertEquals(1_000, middle.timeMs)
    }

    @Test
    fun maxSpeedUsesTimeBetweenPoints() {
        val points = listOf(
            TrackPoint(52.0, 4.0, 0.0, 0),
            TrackPoint(52.001, 4.0, 0.0, 10_000),
            TrackPoint(52.003, 4.0, 0.0, 20_000),
        )
        // ~111 m / 10 s = 11.1 m/s, then ~222 m / 10 s = 22.2 m/s.
        assertEquals(22.2, RouteMath.maxSpeedMps(points), 0.5)
        assertEquals(0.0, RouteMath.maxSpeedMps(emptyList()), 1e-9)
    }
}
