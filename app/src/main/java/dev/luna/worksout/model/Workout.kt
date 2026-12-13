package dev.luna.worksout.model

import org.json.JSONArray
import org.json.JSONObject

/** One recorded GPS sample. Elevation is 0 when the fix had no altitude. */
data class TrackPoint(
    val lat: Double,
    val lon: Double,
    val ele: Double,
    val timeMs: Long,
)

/**
 * A saved workout. The JSON shape matches the desktop app's activity files, so
 * a copied file opens in both places; GPX is the friendlier bridge.
 */
data class Workout(
    val id: String,
    val name: String,
    val type: String,
    val notes: String,
    val source: String,
    val startedMs: Long,
    val elapsedS: Long,
    val distanceM: Double,
    val elevationGainM: Double,
    val points: List<TrackPoint>,
    val maxSpeedMps: Double = 0.0,
) {
    val averageSpeedMps: Double
        get() = if (elapsedS > 0) distanceM / elapsedS.toDouble() else 0.0

    fun toJson(): String {
        val root = JSONObject()
            .put("version", 1)
            .put("id", id)
            .put("name", name)
            .put("type", type)
            .put("notes", notes)
            .put("source", source)
            .put("started_ms", startedMs)
            .put("elapsed_s", elapsedS)
            .put("distance_m", distanceM)
            .put("elevation_gain_m", elevationGainM)
            .put("max_speed_mps", maxSpeedMps)
        val array = JSONArray()
        for (point in points) {
            array.put(
                JSONArray()
                    .put(point.lat)
                    .put(point.lon)
                    .put(point.ele)
                    .put(point.timeMs),
            )
        }
        root.put("points", array)
        return root.toString(2)
    }

    companion object {
        /** The name a user should see after typing one into the review field. */
        fun cleanedName(raw: String): String =
            raw.trim().replace(Regex("\\s+"), " ").take(80).trim()

        fun fromJson(text: String): Workout? = runCatching {
            val root = JSONObject(text)
            val array = root.optJSONArray("points") ?: JSONArray()
            val points = ArrayList<TrackPoint>(array.length())
            for (index in 0 until array.length()) {
                val raw = array.optJSONArray(index) ?: continue
                points += TrackPoint(
                    lat = raw.getDouble(0),
                    lon = raw.getDouble(1),
                    ele = raw.optDouble(2, 0.0),
                    timeMs = raw.optLong(3),
                )
            }
            Workout(
                id = root.getString("id"),
                name = root.optString("name", "Workout"),
                type = root.optString("type", "run"),
                notes = root.optString("notes", ""),
                source = root.optString("source", "phone"),
                startedMs = root.optLong("started_ms"),
                elapsedS = root.optLong("elapsed_s"),
                distanceM = root.optDouble("distance_m", 0.0),
                elevationGainM = root.optDouble("elevation_gain_m", 0.0),
                points = points,
                maxSpeedMps = root.optDouble("max_speed_mps", 0.0),
            )
        }.getOrNull()
    }
}
