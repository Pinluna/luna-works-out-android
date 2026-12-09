package dev.luna.worksout.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProfileTest {
    @Test
    fun roundTripPreservesTheProfile() {
        val profile = Profile("Luna V", Profile.GENDER_WOMAN, LocalDate.of(1992, 3, 4))
        val parsed = Profile.fromJson(profile.toJson())
        assertNotNull(parsed)
        assertEquals("Luna V", parsed!!.name)
        assertEquals(Profile.GENDER_WOMAN, parsed.gender)
        assertEquals(LocalDate.of(1992, 3, 4), parsed.birthDate)
        assertTrue(parsed.isComplete)
    }

    @Test
    fun readsADesktopProfileFile() {
        // The desktop app writes these extra keys; they must not upset us.
        val json = JSONObject()
            .put("version", 1)
            .put("name", "  Luna   Vega ")
            .put("gender", "man")
            .put("birth_date", "1988-11-20")
            .put("track_body", true)
            .put("measurements", JSONArray().put(JSONObject().put("height_cm", 171.0)))
            .toString()
        val parsed = Profile.fromJson(json)
        assertNotNull(parsed)
        assertEquals("Luna Vega", parsed!!.name)
        assertEquals(Profile.GENDER_MAN, parsed.gender)
        assertEquals(LocalDate.of(1988, 11, 20), parsed.birthDate)
    }

    @Test
    fun unknownGenderFallsBackToUnspecified() {
        val parsed = Profile.fromJson(
            JSONObject().put("name", "A").put("gender", "something-else").toString(),
        )
        assertEquals(Profile.GENDER_UNSPECIFIED, parsed!!.gender)
    }

    @Test
    fun desktopNonBinaryGenderSurvives() {
        val parsed = Profile.fromJson(
            JSONObject().put("name", "A").put("gender", "nonbinary").toString(),
        )
        assertEquals(Profile.GENDER_NONBINARY, parsed!!.gender)
    }

    @Test
    fun cleansAndCapsTheName() {
        assertEquals("Luna Vega", Profile.cleanedName("  Luna \n\t Vega  "))
        assertEquals(80, Profile.cleanedName("x".repeat(200)).length)
    }

    @Test
    fun computesAgeFromBirthDate() {
        val born = LocalDate.now().minusYears(30).minusDays(1)
        val profile = Profile("A", Profile.GENDER_UNSPECIFIED, born)
        assertEquals(30, profile.age)
    }

    @Test
    fun incompleteWithoutNameOrBirthDate() {
        assertFalse(Profile(name = "Luna").isComplete)
        assertFalse(Profile(birthDate = LocalDate.of(1990, 1, 1)).isComplete)
        assertFalse(Profile.fromJson("""{"name":""}""")!!.isComplete)
    }

    @Test
    fun malformedJsonIsRejected() {
        assertNull(Profile.fromJson("{not json"))
    }
}
