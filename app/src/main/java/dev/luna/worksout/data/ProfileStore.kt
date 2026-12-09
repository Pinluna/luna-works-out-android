package dev.luna.worksout.data

import android.content.Context
import java.io.File

/**
 * One profile.json in app-private storage, written to a temp file and renamed
 * so a crash cannot leave a half-written profile behind. Only the owner can
 * read or write it.
 */
class ProfileStore(directory: File) {
    constructor(context: Context) : this(context.filesDir)

    private val file = File(directory, "profile.json")

    fun exists(): Boolean = file.exists()

    fun load(): Profile? {
        if (!file.exists()) return null
        return runCatching { Profile.fromJson(file.readText()) }.getOrNull()
    }

    fun save(profile: Profile) {
        val temp = File(file.parentFile ?: file.absoluteFile.parentFile, "profile.json.part")
        temp.writeText(profile.toJson())
        temp.setReadable(true, true)
        temp.setWritable(true, true)
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
        file.setReadable(true, true)
        file.setWritable(true, true)
    }
}
