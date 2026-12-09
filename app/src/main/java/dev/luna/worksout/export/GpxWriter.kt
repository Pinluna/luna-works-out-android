package dev.luna.worksout.export

import dev.luna.worksout.model.Workout
import java.io.File
import java.time.Instant
import java.util.Locale

/** Writes a plain GPX 1.1 track that the desktop app can import back. */
object GpxWriter {
    fun write(workout: Workout, file: File) {
        file.parentFile?.mkdirs()
        file.bufferedWriter().use { out ->
            out.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            out.appendLine(
                """<gpx version="1.1" creator="Luna Works Out" """ +
                    """xmlns="http://www.topografix.com/GPX/1/1">""",
            )
            out.appendLine("  <metadata>")
            out.appendLine("    <name>${escape(workout.name)}</name>")
            out.appendLine("    <type>${escape(workout.type)}</type>")
            out.appendLine("    <time>${Instant.ofEpochMilli(workout.startedMs)}</time>")
            out.appendLine("  </metadata>")
            out.appendLine("  <trk>")
            out.appendLine("    <name>${escape(workout.name)}</name>")
            out.appendLine("    <type>${escape(workout.type)}</type>")
            out.appendLine("    <trkseg>")
            for (point in workout.points) {
                out.appendLine(
                    String.format(
                        Locale.US,
                        "      <trkpt lat=\"%.6f\" lon=\"%.6f\">",
                        point.lat,
                        point.lon,
                    ),
                )
                if (point.ele > 0.0) {
                    out.appendLine(String.format(Locale.US, "        <ele>%.1f</ele>", point.ele))
                }
                if (point.timeMs > 0) {
                    out.appendLine("        <time>${Instant.ofEpochMilli(point.timeMs)}</time>")
                }
                out.appendLine("      </trkpt>")
            }
            out.appendLine("    </trkseg>")
            out.appendLine("  </trk>")
            out.appendLine("</gpx>")
        }
    }

    fun suggestedFileName(workout: Workout): String = "${workout.id}.gpx"

    private fun escape(text: String): String = buildString(text.length) {
        for (character in text) {
            when (character) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(character)
            }
        }
    }
}
