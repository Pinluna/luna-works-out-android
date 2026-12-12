package dev.luna.worksout.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.Period

/**
 * The person using the phone. It lives only in this app's private storage and
 * uses the same field names as the desktop app's profile.json, so a copied file
 * is understood in both places.
 */
data class Profile(
    val name: String = "",
    val gender: String = GENDER_UNSPECIFIED,
    val birthDate: LocalDate? = null,
) {
    val isComplete: Boolean
        get() = name.isNotBlank() && birthDate != null && hasActivityGender

    /** The activity artwork only has a woman and a man set, so one is required. */
    val hasActivityGender: Boolean
        get() = gender == GENDER_WOMAN || gender == GENDER_MAN

    /** Whole years, or -1 when there is no valid date of birth. */
    val age: Int
        get() {
            val date = birthDate ?: return -1
            return Period.between(date, LocalDate.now()).years.coerceAtLeast(0)
        }

    fun toJson(): String = JSONObject()
        .put("version", 1)
        .put("name", cleanedName(name))
        .put("gender", normalizeGender(gender))
        .put("birth_date", birthDate?.toString() ?: "")
        .toString(2)

    companion object {
        const val GENDER_WOMAN = "woman"
        const val GENDER_MAN = "man"
        const val GENDER_NONBINARY = "nonbinary"
        const val GENDER_UNSPECIFIED = "unspecified"

        fun cleanedName(raw: String): String =
            raw.trim().replace(Regex("\\s+"), " ").take(80).trim()

        fun normalizeGender(raw: String): String = when (raw.trim().lowercase()) {
            GENDER_WOMAN -> GENDER_WOMAN
            GENDER_MAN -> GENDER_MAN
            GENDER_NONBINARY -> GENDER_NONBINARY
            else -> GENDER_UNSPECIFIED
        }

        fun fromJson(text: String): Profile? = runCatching {
            val root = JSONObject(text)
            val date = root.optString("birth_date")
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            Profile(
                name = cleanedName(root.optString("name")),
                gender = normalizeGender(root.optString("gender")),
                birthDate = date,
            )
        }.getOrNull()
    }
}
