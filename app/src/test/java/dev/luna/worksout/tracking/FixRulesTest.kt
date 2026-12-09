package dev.luna.worksout.tracking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixRulesTest {
    @Test
    fun acceptsAFreshFixAtTheLimit() {
        assertTrue(FixRules.isConfirmed(10f, 0))
        assertTrue(FixRules.isConfirmed(4.5f, FixRules.MAX_AGE_MS))
    }

    @Test
    fun rejectsAFixWorseThanTenMetres() {
        assertFalse(FixRules.isConfirmed(10.1f, 0))
        assertFalse(FixRules.isConfirmed(35f, 500))
    }

    @Test
    fun rejectsAStaleFix() {
        assertFalse(FixRules.isConfirmed(5f, FixRules.MAX_AGE_MS + 1))
        assertFalse(FixRules.isConfirmed(5f, -1))
    }

    @Test
    fun rejectsAMissingAccuracy() {
        assertFalse(FixRules.isConfirmed(-1f, 0))
        assertFalse(FixRules.isConfirmed(-0.5f, 0))
        assertTrue(FixRules.isConfirmed(0f, 0))
    }
}
