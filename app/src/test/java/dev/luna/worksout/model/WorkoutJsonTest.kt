package dev.luna.worksout.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutJsonTest {
    private val sample = Workout(
        id = "20261209-081500-ab12",
        name = "Morning run",
        type = "run",
        notes = "Along the river",
        source = "phone",
        startedMs = 1_766_000_000_000,
        elapsedS = 1_845,
        distanceM = 5_120.4,
        elevationGainM = 42.0,
        points = listOf(
            TrackPoint(52.3791, 4.9003, 12.5, 1_766_000_000_000),
            TrackPoint(52.3801, 4.9013, 13.0, 1_766_000_001_000),
        ),
        maxSpeedMps = 4.2,
    )

    @Test
    fun roundTripPreservesEveryField() {
        val parsed = Workout.fromJson(sample.toJson())
        assertNotNull(parsed)
        assertEquals(sample.id, parsed!!.id)
        assertEquals(sample.name, parsed.name)
        assertEquals(sample.type, parsed.type)
        assertEquals(sample.notes, parsed.notes)
        assertEquals(sample.source, parsed.source)
        assertEquals(sample.startedMs, parsed.startedMs)
        assertEquals(sample.elapsedS, parsed.elapsedS)
        assertEquals(sample.distanceM, parsed.distanceM, 1e-6)
        assertEquals(sample.elevationGainM, parsed.elevationGainM, 1e-6)
        assertEquals(sample.maxSpeedMps, parsed.maxSpeedMps, 1e-6)
        assertEquals(2, parsed.points.size)
        assertEquals(52.3791, parsed.points[0].lat, 1e-9)
        assertEquals(4.9003, parsed.points[0].lon, 1e-9)
        assertEquals(12.5, parsed.points[0].ele, 1e-9)
        assertEquals(1_766_000_000_000, parsed.points[0].timeMs)
    }

    @Test
    fun usesTheDesktopFileSchema() {
        val root = JSONObject(sample.toJson())
        assertEquals(1, root.getInt("version"))
        assertEquals("20261209-081500-ab12", root.getString("id"))
        assertTrue(root.getJSONArray("points").length() == 2)
        for (key in listOf(
            "version", "id", "name", "type", "notes", "source",
            "started_ms", "elapsed_s", "distance_m", "elevation_gain_m",
            "max_speed_mps", "points",
        )) {
            if (!root.has(key)) throw AssertionError("missing key $key")
        }
    }

    @Test
    fun missingOptionalFieldsGetDefaults() {
        val minimal = """
            {
              "id": "abc",
              "started_ms": 1700000000000,
              "points": [[52.0, 4.0, 0, 1700000000000]]
            }
        """.trimIndent()
        val parsed = Workout.fromJson(minimal)!!
        assertEquals("Workout", parsed.name)
        assertEquals("run", parsed.type)
        assertEquals("", parsed.notes)
        assertEquals("phone", parsed.source)
        assertEquals(0L, parsed.elapsedS)
        assertEquals(0.0, parsed.distanceM, 0.0)
        assertEquals(1, parsed.points.size)
        assertEquals(0.0, parsed.points[0].ele, 0.0)
        assertEquals(0.0, parsed.maxSpeedMps, 0.0)
    }

    @Test
    fun garbageReturnsNullInsteadOfThrowing() {
        assertEquals(null, Workout.fromJson("not json at all"))
        assertEquals(null, Workout.fromJson("""{"name":"missing id"}"""))
    }

    @Test
    fun cleanedNameCollapsesWhitespaceAndTrims() {
        assertEquals("Sunday hike", Workout.cleanedName("  Sunday   hike  "))
        assertEquals("", Workout.cleanedName("   "))
        assertEquals(80, Workout.cleanedName("x".repeat(100)).length)
    }

    @Test
    fun averageSpeedUsesElapsedTime() {
        val workout = sample.copy(distanceM = 5_000.0, elapsedS = 1_000)
        assertEquals(5.0, workout.averageSpeedMps, 1e-9)
        assertEquals(0.0, workout.copy(elapsedS = 0).averageSpeedMps, 1e-9)
    }
}
