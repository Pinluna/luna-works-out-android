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
}
