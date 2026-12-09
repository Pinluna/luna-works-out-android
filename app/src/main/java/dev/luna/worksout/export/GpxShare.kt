package dev.luna.worksout.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.luna.worksout.model.Workout
import java.io.File

/** Writes the workout to the share cache and opens the system share sheet. */
object GpxShare {
    fun share(context: Context, workout: Workout) {
        val file = File(context.cacheDir, "gpx/${GpxWriter.suggestedFileName(workout)}")
        GpxWriter.write(workout, file)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.files",
            file,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, workout.name)
            clipData = ClipData.newRawUri(workout.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Export GPX").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
