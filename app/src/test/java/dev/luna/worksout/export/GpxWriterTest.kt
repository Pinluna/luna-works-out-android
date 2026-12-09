package dev.luna.worksout.export

import dev.luna.worksout.model.TrackPoint
import dev.luna.worksout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class GpxWriterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val workout = Workout(
        id = "20261209-081500-ab12",
        name = "Luna's <morning> & run",
        type = "run",
        notes = "",
        source = "phone",
        startedMs = 1_766_000_000_000,
        elapsedS = 600,
        distanceM = 2_000.0,
        elevationGainM = 12.0,
        points = listOf(
            TrackPoint(52.3791, 4.9003, 12.5, 1_766_000_000_000),
            TrackPoint(52.3801, 4.9013, 0.0, 1_766_000_001_000),
        ),
    )

    @Test
    fun writesParseableGpxWithEveryTrackPoint() {
        val file = File(folder.root, "route.gpx")
        GpxWriter.write(workout, file)
        assertTrue(file.exists())

        val document = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(file)
        val root = document.documentElement
        assertEquals("gpx", root.localName)
        assertEquals("1.1", root.getAttribute("version"))
        assertEquals("Luna Works Out", root.getAttribute("creator"))

        val points = document.getElementsByTagName("trkpt")
        assertEquals(2, points.length)
        val first = points.item(0)
        assertEquals(52.3791, first.attributes.getNamedItem("lat").nodeValue.toDouble(), 1e-6)
        assertEquals(4.9003, first.attributes.getNamedItem("lon").nodeValue.toDouble(), 1e-6)
    }

    @Test
    fun escapesNamesAndOmitsMissingElevation() {
        val file = File(folder.root, "route.gpx")
        GpxWriter.write(workout, file)
        val text = file.readText()
        assertTrue(text.contains("Luna&apos;s &lt;morning&gt; &amp; run"))
        // The second point has no altitude, so it has no <ele> child. The first
        // one does.
        assertEquals(1, Regex("<ele>").findAll(text).count())
    }

    @Test
    fun fileNameUsesTheWorkoutId() {
        assertEquals("20261209-081500-ab12.gpx", GpxWriter.suggestedFileName(workout))
    }

    @Test
    fun writesTimesAsIso8601() {
        val file = File(folder.root, "route.gpx")
        GpxWriter.write(workout, file)
        assertTrue(file.readText().contains("<time>2025-12-17T19:33:20Z</time>"))
    }
}
