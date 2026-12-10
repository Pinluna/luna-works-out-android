package dev.luna.worksout.ui

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FormatsTest {
    @Before
    fun fixLocale() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun distanceSwitchesToKilometresAtOneThousandMetres() {
        assertEquals("742 m", formatDistance(742.4))
        assertEquals("1.23 km", formatDistance(1_234.0))
        assertEquals("1.2 km", formatDistanceShort(1_234.0))
    }

    @Test
    fun durationHidesHoursUntilNeeded() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("9:05", formatDuration(545_000))
        assertEquals("1:01:01", formatDuration(3_661_000))
        assertEquals("0:00", formatDuration(-5_000))
    }

    @Test
    fun paceIsMinutesPerKilometre() {
        // 3.333 m/s is exactly 5:00 per km.
        assertEquals("5:00", formatPace(1000.0 / 300.0))
        assertEquals("4:30", formatPace(1000.0 / 270.0))
        assertEquals("--:--", formatPace(0.0))
        assertEquals("--:--", formatPace(0.19))
    }

    @Test
    fun speedIsKilometresPerHour() {
        assertEquals("36.0", formatSpeedKmh(10.0))
        assertEquals("0.0", formatSpeedKmh(0.0))
    }

    @Test
    fun elevationIsWholeMetres() {
        assertEquals("128 m", formatElevation(127.6))
    }

    @Test
    fun altitudeHandlesMissingFixes() {
        assertEquals("128 m", formatAltitude(127.6))
        assertEquals("--", formatAltitude(null))
        assertEquals("--", formatAltitude(Double.NaN))
    }

    @Test
    fun speedometerScaleDependsOnActivity() {
        assertEquals(20, speedLimitKmh("run"))
        assertEquals(20, speedLimitKmh("walk"))
        assertEquals(20, speedLimitKmh("hike"))
        assertEquals(40, speedLimitKmh("ride"))
        assertEquals(300, speedLimitKmh("drive"))
        assertEquals("Drive", typeLabel("drive"))
        assertEquals("Run", typeLabel("something-else"))
    }
}
