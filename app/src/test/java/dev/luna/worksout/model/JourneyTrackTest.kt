package dev.luna.worksout.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyTrackTest {
    private val line = listOf(
        TrackPoint(52.0, 4.0, 10.0, 0),
        TrackPoint(52.001, 4.0, 12.0, 10_000),
        TrackPoint(52.002, 4.0, 18.0, 20_000),
        TrackPoint(52.003, 4.0, 14.0, 30_000),
    )

    @Test
    fun progressMapsOntoDistanceAndTime() {
        val track = JourneyTrack(line, elapsedS = 30)
        assertEquals(track.totalM, track.distanceAt(1f), 1e-9)
        assertEquals(0.0, track.distanceAt(-1f), 1e-9)
        assertEquals(30_000L, track.elapsedMsAt(1f))
        assertEquals(15_000L, track.elapsedMsAt(0.5f))
    }

    @Test
    fun positionInterpolatesBetweenSamples() {
        val track = JourneyTrack(line, elapsedS = 30)
        val middle = track.positionAt(0.5f)!!
        assertEquals(52.0015, middle.lat, 1e-6)
        assertEquals(4.0, middle.lon, 1e-9)
        assertEquals(15.0, middle.ele, 0.01)
    }

    @Test
    fun speedAndElevationFollowTheHead() {
        val track = JourneyTrack(line, elapsedS = 30)
        // 111 m between samples every 10 s ≈ 11.1 m/s.
        assertEquals(11.1, track.speedAt(0.5f), 1.5)
        assertEquals(15.0, track.elevationAt(0.5f), 0.2)
    }

    @Test
    fun climbAccumulatesWithTheNoiseGate() {
        val track = JourneyTrack(line, elapsedS = 30)
        // 10 -> 12 is under 1.5 m, 12 -> 18 adds 6, 18 -> 14 is a descent.
        assertEquals(8.0, track.totalGainM, 0.01)
        assertEquals(8.0, track.gainAt(1f), 0.01)
        assertEquals(0.0, track.gainAt(0f), 0.01)
    }

    @Test
    fun northboundRouteHasZeroBearing() {
        val track = JourneyTrack(line, elapsedS = 30)
        assertEquals(0.0, track.bearingAt(0.5f), 1.0)
    }

    @Test
    fun emptyAndSinglePointTracksStaySafe() {
        val empty = JourneyTrack(emptyList(), elapsedS = 0)
        assertEquals(0.0, empty.totalM, 1e-9)
        assertNull(empty.positionAt(0.5f))
        assertEquals(0.0, empty.speedAt(0.5f), 1e-9)

        val single = JourneyTrack(listOf(TrackPoint(52.0, 4.0, 5.0, 0)), elapsedS = 0)
        assertEquals(0.0, single.totalM, 1e-9)
        assertEquals(5.0, single.elevationAt(0.5f), 1e-9)
        assertTrue(single.speedAt(0.5f) == 0.0)
    }
}
