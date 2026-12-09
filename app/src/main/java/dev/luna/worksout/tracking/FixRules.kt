package dev.luna.worksout.tracking

/**
 * The rule that decides whether a fix is good enough to start a workout.
 * Kept free of Android types so it can be unit-tested on the JVM.
 */
object FixRules {
    /** A fix must be at least this accurate before recording may start. */
    const val REQUIRED_ACCURACY_M = 10f

    /**
     * How old a fix may be and still count. The fused provider often hands a
     * position that is a few seconds old, and rejecting it would send us back
     * to a cold, slow satellite search.
     */
    const val MAX_AGE_MS = 15_000L

    fun isConfirmed(accuracyM: Float, ageMs: Long): Boolean =
        accuracyM >= 0f && accuracyM <= REQUIRED_ACCURACY_M && ageMs in 0..MAX_AGE_MS
}
