package dev.luna.worksout.data

import dev.luna.worksout.model.TrackPoint
import dev.luna.worksout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkoutStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun workout(id: String, startedMs: Long = 1_000L) = Workout(
        id = id,
        name = "Morning run",
        type = "run",
        notes = "",
        source = "phone",
        startedMs = startedMs,
        elapsedS = 60,
        distanceM = 500.0,
        elevationGainM = 4.0,
        points = listOf(
            TrackPoint(52.0, 4.0, 10.0, startedMs),
            TrackPoint(52.001, 4.0, 11.0, startedMs + 60_000),
        ),
    )

    @Test
    fun draftStaysOutOfTheSavedList() {
        val store = WorkoutStore(temp.newFolder("activities"))
        store.saveDraft(workout("draft-1"))
        assertTrue(store.list().isEmpty())
        assertNull(store.find("draft-1"))
        assertNotNull(store.draft())
    }

    @Test
    fun theNewestDraftWins() {
        val store = WorkoutStore(temp.newFolder("activities"))
        store.saveDraft(workout("older", startedMs = 1_000L))
        store.saveDraft(workout("newer", startedMs = 5_000L))
        assertEquals("newer", store.draft()?.id)
    }

    @Test
    fun savingAndDeletingADraftProducesAWorkout() {
        val store = WorkoutStore(temp.newFolder("activities"))
        store.saveDraft(workout("draft-1"))
        store.save(store.draft()!!)
        assertTrue(store.deleteDraft("draft-1"))
        assertNull(store.draft())
        assertEquals(1, store.list().size)
        assertEquals("draft-1", store.list().first().id)
    }

    @Test
    fun deletingAWorkoutKeepsItsDraftIndependent() {
        val store = WorkoutStore(temp.newFolder("activities"))
        store.saveDraft(workout("draft-1"))
        assertFalse(store.delete("draft-1"))
        assertTrue(store.deleteDraft("draft-1"))
    }
}
