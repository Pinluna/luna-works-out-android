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

    fun save(workout: Workout): File {
        val target = File(dir, "${workout.id}.json")
        val temp = File(dir, "${workout.id}.json.part")
        temp.writeText(workout.toJson())
        if (!temp.renameTo(target)) {
            target.delete()
            temp.renameTo(target)
        }
        return target
    }

    fun delete(id: String): Boolean = File(dir, "$id.json").delete()

    private fun read(file: File): Workout? =
        runCatching { Workout.fromJson(file.readText()) }.getOrNull()
}
