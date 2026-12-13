package dev.luna.worksout.data

import android.content.Context
import dev.luna.worksout.model.Workout
import java.io.File

/**
 * One JSON file per workout, written to a temp file and renamed, so a crash
 * cannot leave a half-written activity behind.
 */
class WorkoutStore(directory: File) {
    constructor(context: Context) : this(File(context.filesDir, "activities"))

    private val dir: File = directory.also { it.mkdirs() }

    fun list(): List<Workout> =
        dir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.mapNotNull(::read)
            ?.sortedByDescending { it.startedMs }
            ?: emptyList()

    fun find(id: String): Workout? {
        val file = File(dir, "$id.json")
        return if (file.exists()) read(file) else null
    }

    fun save(workout: Workout): File = write("${workout.id}.json", workout)

    /**
     * A finished recording waiting for the user to review it and give it a
     * name. Drafts use a different extension so they never appear in [list]
     * and can survive the app being killed while the review screen is open.
     */
    fun saveDraft(workout: Workout): File = write("${workout.id}.draft", workout)

    fun draft(): Workout? =
        dir.listFiles { file -> file.isFile && file.name.endsWith(".draft") }
            ?.mapNotNull(::read)
            ?.maxByOrNull { it.startedMs }

    fun deleteDraft(id: String): Boolean = File(dir, "$id.draft").delete()

    fun delete(id: String): Boolean = File(dir, "$id.json").delete()

    private fun write(name: String, workout: Workout): File {
        val target = File(dir, name)
        val temp = File(dir, "$name.part")
        temp.writeText(workout.toJson())
        if (!temp.renameTo(target)) {
            target.delete()
            temp.renameTo(target)
        }
        return target
    }

    private fun read(file: File): Workout? =
        runCatching { Workout.fromJson(file.readText()) }.getOrNull()
}
