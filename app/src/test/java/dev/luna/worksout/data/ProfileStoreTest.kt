package dev.luna.worksout.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class ProfileStoreTest {
    @Test
    fun savesAtomicallyAndLoadsTheSameProfile() {
        val dir = Files.createTempDirectory("luna-profile").toFile()
        val store = ProfileStore(dir)
        assertNull(store.load())

        val profile = Profile("Luna Vega", Profile.GENDER_WOMAN, LocalDate.of(1991, 6, 15))
        store.save(profile)

        assertTrue(File(dir, "profile.json").exists())
        assertFalse(File(dir, "profile.json.part").exists())
        assertEquals(profile, store.load())
    }

    @Test
    fun overwritesAnExistingProfile() {
        val dir = Files.createTempDirectory("luna-profile").toFile()
        val store = ProfileStore(dir)
        store.save(Profile("First", Profile.GENDER_MAN, LocalDate.of(1980, 1, 1)))
        store.save(Profile("Second", Profile.GENDER_WOMAN, LocalDate.of(1990, 2, 2)))
        assertEquals("Second", store.load()!!.name)
    }

    @Test
    fun corruptFileLoadsAsNothingInsteadOfCrashing() {
        val dir = Files.createTempDirectory("luna-profile").toFile()
        File(dir, "profile.json").writeText("{half-written")
        assertNull(ProfileStore(dir).load())
    }
}
