package dev.luna.worksout.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import dev.luna.worksout.model.JourneyTrack
import dev.luna.worksout.model.Workout
import dev.luna.worksout.ui.activityMarkerDrawable
import dev.luna.worksout.ui.formatDistanceShort
import dev.luna.worksout.ui.formatDuration
import dev.luna.worksout.ui.formatElevation
import dev.luna.worksout.ui.formatPace
import dev.luna.worksout.ui.formatSpeedKmh
import dev.luna.worksout.ui.typeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders a workout as a short, silent portrait video with the map, route,
 * moving activity marker and live overlays burned in. The output is exactly
 * 1080×1920 at 30 fps, H.264 MP4, saved in Movies/Luna Works Out.
 *
 * Nothing is screen-recorded: every frame is drawn straight into the encoder's
 * input surface, so the result is crisp and does not need a capture permission.
 */
object VideoExporter {
    private const val WIDTH = 1080
    private const val HEIGHT = 1920
    private const val FPS = 30
    private const val DURATION_SECONDS = 30

    private const val MAP_TOP = 232f
    private const val MAP_BOTTOM = 1250f
    private const val MAP_CENTER_X = WIDTH / 2f
    private const val MAP_CENTER_Y = MAP_TOP + (MAP_BOTTOM - MAP_TOP) / 2f

    private const val ACCENT = 0xFF54C8F2.toInt()
    private const val INK = 0xFFF5F7FF.toInt()
    private const val MUTED = 0x99FFFFFF.toInt()
    private const val MARGIN = 64f

    data class Result(
        val uri: Uri,
        val displayName: String,
        val location: String,
    )

    suspend fun export(
        context: Context,
        workout: Workout,
        gender: String,
        onProgress: (Float) -> Unit,
    ): Result = withContext(Dispatchers.Default) {
        require(workout.points.size >= 2) { "This route has no drawable track" }
        val track = JourneyTrack(workout.points, workout.elapsedS, workout.maxSpeedMps)
        val displayName = suggestedFileName(workout)
        val tempDir = File(context.cacheDir, "video").apply { mkdirs() }
        val temp = File(tempDir, "render.mp4")
        temp.delete()

        onProgress(0.01f)
        val mosaic = buildMosaic(context, track) { p -> onProgress(0.02f + p * 0.16f) }
        ensureActive()
        onProgress(0.18f)

        val marker = buildMarker(context, workout.type, gender)
        val renderer = FrameRenderer(
            context = context,
            workout = workout,
            track = track,
            mosaic = mosaic,
            marker = marker,
        )

        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            WIDTH,
            HEIGHT,
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
            )
            setInteger(MediaFormat.KEY_BIT_RATE, 9_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        var codec: MediaCodec? = null
        var surface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var started = false
        var trackIndex = -1
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()
            muxer = MediaMuxer(temp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val inputSurface = surface ?: error("The encoder did not provide an input surface")
            val info = MediaCodec.BufferInfo()
            // Surface input has no API for setting a presentation time. The
            // encoder emits frames in order, so stamp them here instead of
            // trusting the wall-clock time at which each frame was queued.
            var nextPtsUs = 0L

            fun drain(endOfStream: Boolean): Boolean {
                var done = false
                var idle = 0
                while (true) {
                    val status = codec!!.dequeueOutputBuffer(info, if (endOfStream) 20_000 else 0)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) return false
                            idle++
                            if (idle > 500) return false
                            continue
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            trackIndex = muxer!!.addTrack(codec!!.outputFormat)
                            muxer!!.start()
                            started = true
                        }
                        status >= 0 -> {
                            val buffer = codec!!.getOutputBuffer(status)
                            if (buffer != null) {
                                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                                    info.size = 0
                                }
                                if (info.size > 0 && started) {
                                    buffer.position(info.offset)
                                    buffer.limit(info.offset + info.size)
                                    info.presentationTimeUs = nextPtsUs
                                    nextPtsUs += 1_000_000L / FPS
                                    muxer!!.writeSampleData(trackIndex, buffer, info)
                                }
                                codec!!.releaseOutputBuffer(status, false)
                                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    done = true
                                }
                            }
                        }
                    }
                    if (done) return true
                    if (endOfStream && status == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        // Keep waiting for the encoder to flush the tail.
                        continue
                    }
                }
            }

            val frames = DURATION_SECONDS * FPS
            for (frame in 0 until frames) {
                ensureActive()
                val progress = frame / (frames - 1).toFloat()
                val canvas = try {
                    // Codec input surfaces prefer a hardware-accelerated canvas;
                    // a plain lockCanvas can produce garbled or empty frames on
                    // some devices. Fall back for the ones that reject it.
                    inputSurface.lockHardwareCanvas()
                } catch (_: Throwable) {
                    inputSurface.lockCanvas(null)
                } ?: error("The video encoder did not provide a canvas")
                try {
                    renderer.draw(canvas, progress)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drain(false)
                if (frame % 5 == 0) {
                    onProgress(0.2f + 0.76f * frame / frames)
                }
            }
            codec.signalEndOfInputStream()
            drain(true)
            if (!started) error("The video encoder produced no frames")
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { surface?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }

        ensureActive()
        onProgress(0.98f)
        val result = saveToMovies(context, temp, displayName)
        temp.delete()
        onProgress(1f)
        result
    }

    fun share(context: Context, result: Result) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, result.uri)
            putExtra(Intent.EXTRA_SUBJECT, result.displayName)
            clipData = ClipData.newRawUri(result.displayName, result.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Share journey video")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Morning-run-2026-12-10.mp4, as requested. */
    fun suggestedFileName(workout: Workout): String {
        val at = Instant.ofEpochMilli(workout.startedMs).atZone(ZoneId.systemDefault())
        val part = when (at.hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..21 -> "Evening"
            else -> "Night"
        }
        val type = typeLabel(workout.type).lowercase(Locale.US)
        val date = at.format(DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US))
        return "$part-$type-$date.mp4"
    }

    private fun saveToMovies(context: Context, temp: File, displayName: String): Result {
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Luna Works Out")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: error("Could not create the video in Movies")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    temp.inputStream().use { input -> input.copyTo(output) }
                } ?: error("Could not open the video for writing")
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (error: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
            return Result(uri, displayName, "Movies/Luna Works Out")
        }

        @Suppress("DEPRECATION")
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val dir = File(movies, "Luna Works Out").apply { mkdirs() }
        val file = File(dir, displayName)
        temp.copyTo(file, overwrite = true)
        MediaScannerConnection.scanFile(
            context,
            arrayOf(file.absolutePath),
            arrayOf("video/mp4"),
            null,
        )
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.files",
            file,
        )
        return Result(uri, displayName, "Movies/Luna Works Out")
    }

    private class FrameRenderer(
        private val context: Context,
        private val workout: Workout,
        private val track: JourneyTrack,
        private val mosaic: Mosaic,
        private val marker: Bitmap,
    ) {
        private val background: Paint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(),
                intArrayOf(0xFF05070C.toInt(), 0xFF0A1728.toInt(), 0xFF05060A.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        private val label = paint(21f, MUTED, mono = true)
        private val smallLabel = paint(18f, MUTED, mono = true)
        private val white = paint(40f, INK)
        private val accent = paint(24f, ACCENT, mono = true)
        private val routeFull = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x66FFFFFF
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val routeGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x3354C8F2
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val routeTravelled = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = ACCENT
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val routePath = Path().also { path ->
            val points = mosaic.route
            if (points.isNotEmpty()) {
                path.moveTo(points.first().x, points.first().y)
                for (index in 1 until points.size) {
                    path.lineTo(points[index].x, points[index].y)
                }
            }
        }
        private val routeMeasure = PathMeasure(routePath, false)
        private val routeLength = routeMeasure.length
        private val scale: Float = mosaic.scale
        private val title = ellipsize(workout.name, paint(56f, INK, bold = true), 610f)
        private val date = DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm", Locale.getDefault())
            .format(Instant.ofEpochMilli(workout.startedMs).atZone(ZoneId.systemDefault()))
        private val type = typeLabel(workout.type).uppercase(Locale.getDefault())
        private val paceMode = workout.type != "ride" && workout.type != "drive"
        private val speedLimit: Float = when (workout.type) {
            "ride" -> 40f
            "drive" -> 300f
            else -> 20f
        }

        fun draw(canvas: Canvas, progress: Float) {
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), background)
            drawHeader(canvas)
            drawMap(canvas, progress)
            drawStats(canvas, progress)
            drawGaugeAndChart(canvas, progress)
            drawFooter(canvas, progress)
        }

        private fun drawHeader(canvas: Canvas) {
            canvas.drawBitmap(marker, MARGIN, 62f, null)
            canvas.drawText("LUNA WORKS OUT", MARGIN + 150f, 100f, accent)
            canvas.drawText(title, MARGIN + 150f, 160f, white)
            canvas.drawText(date, MARGIN + 150f, 200f, label)
            val typePaint = paint(21f, ACCENT, mono = true)
            val width = typePaint.measureText(type)
            val pill = RectF(WIDTH - MARGIN - width - 34f, 74f, WIDTH - MARGIN, 116f)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1F54C8F2 }
            canvas.drawRoundRect(pill, 21f, 21f, pillPaint)
            canvas.drawText(type, pill.left + 17f, pill.centerY() + 8f, typePaint)
        }

        private fun drawMap(canvas: Canvas, progress: Float) {
            val distance = track.distanceAt(progress)
            val head = track.positionAtDistance(distance) ?: return
            val headX = (mosaic.mercatorX(head.lon) - mosaic.originX).toFloat()
            val headY = (mosaic.mercatorY(head.lat) - mosaic.originY).toFloat()

            canvas.save()
            canvas.clipRect(0f, MAP_TOP, WIDTH.toFloat(), MAP_BOTTOM)
            canvas.save()
            // One fixed transform for every frame: the route never pans or
            // rotates. Only the marker below moves along it.
            canvas.translate(MAP_CENTER_X, MAP_CENTER_Y)
            canvas.scale(scale, scale)
            canvas.translate(-mosaic.centerX, -mosaic.centerY)
            canvas.drawBitmap(mosaic.bitmap, 0f, 0f, null)

            routeFull.strokeWidth = 5.5f / scale
            routeGlow.strokeWidth = 18f / scale
            routeTravelled.strokeWidth = 8f / scale
            canvas.drawPath(routePath, routeFull)
            canvas.drawPath(routePath, routeGlow)

            if (progress > 0.002f && routeLength > 0f) {
                val segment = Path()
                routeMeasure.getSegment(0f, routeLength * progress.coerceIn(0f, 1f), segment, true)
                canvas.drawPath(segment, routeTravelled)
            }

            val dot = 6f / scale
            val start = mosaic.route.firstOrNull()
            if (start != null) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
                canvas.drawCircle(start.x, start.y, dot * 1.7f, paint)
                paint.color = 0xFF0A101C.toInt()
                canvas.drawCircle(start.x, start.y, dot * 0.9f, paint)
            }
            val end = mosaic.route.lastOrNull()
            if (end != null) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = INK
                    style = Paint.Style.STROKE
                    strokeWidth = dot * 0.9f
                }
                canvas.drawCircle(end.x, end.y, dot * 1.6f, paint)
            }
            canvas.restore()

            // Blend the map into the dark page at the top and bottom.
            val shade = Paint()
            shade.shader = LinearGradient(
                0f, MAP_TOP, 0f, MAP_TOP + 90f,
                intArrayOf(0xE605070C.toInt(), 0x0005070C),
                floatArrayOf(0f, 0.8f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, MAP_TOP, WIDTH.toFloat(), MAP_TOP + 90f, shade)
            shade.shader = LinearGradient(
                0f, MAP_BOTTOM - 90f, 0f, MAP_BOTTOM,
                intArrayOf(0x0005070C, 0xE605070C.toInt()),
                floatArrayOf(0f, 0.2f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, MAP_BOTTOM - 90f, WIDTH.toFloat(), MAP_BOTTOM, shade)

            // Same fixed transform as the map, so the icon sits exactly on
            // the play head without moving the scenery under it.
            val markerX = MAP_CENTER_X + (headX - mosaic.centerX) * scale
            val markerY = MAP_CENTER_Y + (headY - mosaic.centerY) * scale
            canvas.drawBitmap(
                marker,
                markerX - marker.width / 2f,
                markerY - marker.height / 2f,
                null,
            )
            canvas.drawText(
                "Imagery © Esri, Maxar",
                WIDTH - MARGIN - smallLabel.measureText("Imagery © Esri, Maxar"),
                MAP_BOTTOM - 16f,
                smallLabel,
            )
            canvas.restore()
        }

        private fun drawStats(canvas: Canvas, progress: Float) {
            val distance = track.distanceAt(progress)
            val elapsed = track.elapsedMsAt(progress)
            val speed = track.speedAt(progress)
            val elevation = track.elevationAt(progress)
            val columns = listOf(
                "DISTANCE" to formatDistanceShort(distance),
                "TIME" to formatDuration(elapsed),
                if (paceMode) "PACE /KM" to formatPace(speed)
                else "SPEED" to "${formatSpeedKmh(speed)} km/h",
                "ALTITUDE" to if (elevation > 0.0) formatElevation(elevation) else "--",
            )
            val columnWidth = (WIDTH - MARGIN * 2) / columns.size
            columns.forEachIndexed { index, (caption, value) ->
                val x = MARGIN + columnWidth * index
                canvas.drawText(caption, x, 1322f, label)
                canvas.drawText(value, x, 1390f, paint(48f, INK, bold = true))
            }
        }

        private fun drawGaugeAndChart(canvas: Canvas, progress: Float) {
            val distance = track.distanceAt(progress)
            val speed = track.speedAt(progress)
            val kmh = (speed * 3.6).toFloat().coerceAtLeast(0f)
            val fraction = (kmh / speedLimit).coerceIn(0f, 1f)

            val cx = 232f
            val cy = 1652f
            val radius = 116f
            val box = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 18f
                strokeCap = Paint.Cap.ROUND
                color = 0x22FFFFFF
            }
            canvas.drawArc(box, 180f, 180f, false, trackPaint)
            trackPaint.color = ACCENT
            canvas.drawArc(box, 180f, 180f * fraction, false, trackPaint)

            val angle = PI + PI * fraction
            val needle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK
                strokeWidth = 6f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx,
                cy,
                cx + cos(angle).toFloat() * radius * 0.76f,
                cy + sin(angle).toFloat() * radius * 0.76f,
                needle,
            )
            canvas.drawCircle(cx, cy, 9f, needle)
            val value = kmh.roundToInt().toString()
            val valuePaint = paint(54f, INK, bold = true).apply {
                setShadowLayer(14f, 0f, 0f, ACCENT)
            }
            canvas.drawText(
                value,
                cx - valuePaint.measureText(value) / 2f,
                cy - 26f,
                valuePaint,
            )
            valuePaint.clearShadowLayer()
            val unit = paint(20f, MUTED, mono = true)
            canvas.drawText("km/h", cx - unit.measureText("km/h") / 2f, cy + 6f, unit)

            // Dim speed scale with the active mark glowing in accent.
            val divisions = if (speedLimit > 40f) 6 else 4
            val active = (fraction * divisions).roundToInt()
            val labelRadius = radius - 18f * 3.05f
            val labelPaint = paint(13f, 0x66FFFFFF, mono = true).apply {
                textAlign = Paint.Align.CENTER
            }
            for (tick in 0..divisions) {
                val a = PI + PI * tick / divisions
                val text = (speedLimit * tick / divisions).roundToInt().toString()
                val x = cx + cos(a).toFloat() * labelRadius
                val baseline = cy + sin(a).toFloat() * labelRadius + 4.5f
                if (tick == active) {
                    labelPaint.clearShadowLayer()
                    labelPaint.color = ACCENT
                    labelPaint.setShadowLayer(16f, 0f, 0f, ACCENT)
                    canvas.drawText(text, x, baseline, labelPaint)
                    labelPaint.clearShadowLayer()
                    labelPaint.color = 0xFFDDF7FF.toInt()
                    canvas.drawText(text, x, baseline, labelPaint)
                } else {
                    labelPaint.clearShadowLayer()
                    labelPaint.color = 0x66FFFFFF
                    canvas.drawText(text, x, baseline, labelPaint)
                }
            }

            drawElevationChart(canvas, progress, distance)
        }

        private fun drawElevationChart(canvas: Canvas, progress: Float, distance: Double) {
            val left = 408f
            val right = WIDTH - MARGIN
            val top = 1524f
            val bottom = 1720f
            val profile = track.altitude
            if (profile.size < 2) {
                canvas.drawText("No altitude recorded", left, top + 60f, smallLabel)
                return
            }
            val minE = track.minElevationM
            val maxE = track.maxElevationM
            val range = (maxE - minE).coerceAtLeast(1.0)
            val total = track.totalM.coerceAtLeast(1.0)

            fun x(value: Double) = left + (value / total * (right - left)).toFloat()
            fun y(value: Double) = (bottom - (value - minE) / range * (bottom - top)).toFloat()

            val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x14FFFFFF }
            for (index in 0..3) {
                val gy = top + (bottom - top) * index / 3f
                canvas.drawLine(left, gy, right, gy, grid)
            }

            val fill = Path().apply {
                moveTo(x(profile.first().first), y(profile.first().second))
                for (index in 1 until profile.size) {
                    lineTo(x(profile[index].first), y(profile[index].second))
                }
                lineTo(x(profile.last().first), bottom)
                lineTo(x(profile.first().first), bottom)
                close()
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    left, top, left, bottom,
                    intArrayOf(0x6654C8F2, 0x0A54C8F2),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawPath(fill, fillPaint)

            val line = Path().apply {
                moveTo(x(profile.first().first), y(profile.first().second))
                for (index in 1 until profile.size) {
                    lineTo(x(profile[index].first), y(profile[index].second))
                }
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = ACCENT
            }
            canvas.drawPath(line, linePaint)

            val headX = x(distance)
            val elevation = track.elevationAt(progress).takeIf { it > 0.0 } ?: minE
            canvas.drawLine(headX, top, headX, bottom, Paint().apply { color = 0x66FFFFFF })
            canvas.drawCircle(headX, y(elevation), 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK })
            canvas.drawCircle(headX, y(elevation), 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT })

            canvas.drawText(
                "0",
                left,
                bottom + 30f,
                smallLabel,
            )
            canvas.drawText(
                formatDistanceShort(total),
                right - smallLabel.measureText(formatDistanceShort(total)),
                bottom + 30f,
                smallLabel,
            )
            canvas.drawText(
                "${minE.roundToInt()} m",
                left,
                top - 12f,
                smallLabel,
            )
            canvas.drawText(
                "${maxE.roundToInt()} m",
                right - smallLabel.measureText("${maxE.roundToInt()} m"),
                top - 12f,
                smallLabel,
            )
        }

        private fun drawFooter(canvas: Canvas, progress: Float) {
            val barLeft = MARGIN
            val barRight = WIDTH - MARGIN
            val barY = 1806f
            val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
            canvas.drawRoundRect(RectF(barLeft, barY, barRight, barY + 8f), 4f, 4f, base)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
            canvas.drawRoundRect(
                RectF(barLeft, barY, barLeft + (barRight - barLeft) * progress.coerceIn(0f, 1f), barY + 8f),
                4f,
                4f,
                fill,
            )
            canvas.drawText(
                "LUNA WORKS OUT · ${workout.name.uppercase(Locale.getDefault())}",
                MARGIN,
                1866f,
                smallLabel,
            )
            val right = formatDuration(track.elapsedMsAt(progress))
            canvas.drawText(
                right,
                WIDTH - MARGIN - smallLabel.measureText(right),
                1866f,
                smallLabel,
            )
        }

        private fun paint(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false): TextPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                typeface = Typeface.create(
                    if (mono) "monospace" else "sans-serif",
                    if (bold) Typeface.BOLD else Typeface.NORMAL,
                )
            }

        private fun ellipsize(text: String, paint: TextPaint, width: Float): String =
            TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()
    }

    private class Mosaic(
        val bitmap: Bitmap,
        val originX: Double,
        val originY: Double,
        val route: List<PointF>,
        val zoom: Int,
        /** Screen pixels per mosaic pixel, fixed for the whole video. */
        val scale: Float,
        /** Centre of the route in mosaic pixels, pinned to the map centre. */
        val centerX: Float,
        val centerY: Float,
    ) {
        fun mercatorX(lon: Double): Double = lonToX(lon, zoom)

        fun mercatorY(lat: Double): Double = latToY(lat, zoom)
    }

    private class MosaicFrame(
        val zoom: Int,
        val scale: Float,
        val centerX: Double,
        val centerY: Double,
        val tileX0: Int,
        val tileY0: Int,
        val tileX1: Int,
        val tileY1: Int,
        val routeSpanPx: Double,
    )

    /**
     * Downloads the satellite tiles covering the route once and lays them into
     * a single bitmap. Cached on disk so the second export is instant and the
     * first one still works over a slow connection.
     */
    private fun buildMosaic(
        context: Context,
        track: JourneyTrack,
        onProgress: (Float) -> Unit,
    ): Mosaic {
        val points = track.points
        val fullZoom = 18
        val xs = DoubleArray(points.size) { lonToX(points[it].lon, fullZoom) }
        val ys = DoubleArray(points.size) { latToY(points[it].lat, fullZoom) }

        // Pick the highest zoom whose route and full-screen still frame both
        // fit the tile budget. Lower zooms cover the same screen area with
        // fewer tiles, so this always terminates.
        var zoom = fullZoom
        var frame = mosaicFrame(xs, ys, fullZoom, zoom)
        while (zoom > 8 && (
                frame.routeSpanPx > 1300.0 ||
                    frame.tileX1 - frame.tileX0 + 1 > 8 ||
                    frame.tileY1 - frame.tileY0 + 1 > 8
                )
        ) {
            zoom--
            frame = mosaicFrame(xs, ys, fullZoom, zoom)
        }

        val divisor = 2.0.pow(fullZoom - zoom)
        val xsZ = DoubleArray(points.size) { xs[it] / divisor }
        val ysZ = DoubleArray(points.size) { ys[it] / divisor }
        val tileX0 = frame.tileX0
        val tileY0 = frame.tileY0
        val tileX1 = frame.tileX1
        val tileY1 = frame.tileY1
        val tileW = tileX1 - tileX0 + 1
        val tileH = tileY1 - tileY0 + 1
        val bitmap = Bitmap.createBitmap(tileW * 256, tileH * 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF0A1420.toInt())

        // A quiet grid keeps the frame from looking empty when tiles are
        // missing (offline, tile server hiccup).
        val grid = Paint().apply { color = 0x10FFFFFF }
        for (x in 0..bitmap.width step 256) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), bitmap.height.toFloat(), grid)
        for (y in 0..bitmap.height step 256) canvas.drawLine(0f, y.toFloat(), bitmap.width.toFloat(), y.toFloat(), grid)

        val tasks = ArrayList<Pair<String, Pair<Int, Int>>>(tileW * tileH)
        for (ty in tileY0..tileY1) {
            for (tx in tileX0..tileX1) {
                tasks += "$zoom/$tx/$ty" to (tx to ty)
            }
        }

        val executor = Executors.newFixedThreadPool(4)
        try {
            val completion = ExecutorCompletionService<Pair<Pair<Int, Int>, Bitmap?>>(executor)
            tasks.forEach { (_, tile) ->
                completion.submit {
                    tile to loadTile(context, zoom, tile.first, tile.second)
                }
            }
            var done = 0
            repeat(tasks.size) {
                val future = completion.take()
                val (tile, tileBitmap) = future.get()
                if (tileBitmap != null) {
                    canvas.drawBitmap(
                        tileBitmap,
                        ((tile.first - tileX0) * 256).toFloat(),
                        ((tile.second - tileY0) * 256).toFloat(),
                        null,
                    )
                    tileBitmap.recycle()
                }
                done++
                onProgress(done / tasks.size.toFloat())
            }
        } finally {
            executor.shutdownNow()
        }

        // Subtle blue cast so imagery matches the app's palette.
        canvas.drawColor(0x1A04101E)

        val originX = tileX0 * 256.0
        val originY = tileY0 * 256.0
        val route = ArrayList<PointF>(points.size)
        for (index in xsZ.indices) {
            route += PointF((xsZ[index] - originX).toFloat(), (ysZ[index] - originY).toFloat())
        }
        return Mosaic(
            bitmap = bitmap,
            originX = originX,
            originY = originY,
            route = route,
            zoom = zoom,
            scale = frame.scale,
            centerX = (frame.centerX - originX).toFloat(),
            centerY = (frame.centerY - originY).toFloat(),
        )
    }

    /**
     * The tile window for a still, route-fitted frame at [zoom]. The window
     * covers the whole map area, not just the route, so the paused video has
     * imagery edge to edge.
     */
    private fun mosaicFrame(
        xs: DoubleArray,
        ys: DoubleArray,
        fullZoom: Int,
        zoom: Int,
    ): MosaicFrame {
        val divisor = 2.0.pow(fullZoom - zoom)
        val minX = (xs.minOrNull() ?: 0.0) / divisor
        val maxX = (xs.maxOrNull() ?: 0.0) / divisor
        val minY = (ys.minOrNull() ?: 0.0) / divisor
        val maxY = (ys.maxOrNull() ?: 0.0) / divisor
        val routeW = (maxX - minX).coerceAtLeast(1.0)
        val routeH = (maxY - minY).coerceAtLeast(1.0)
        val scale = min(
            WIDTH * 0.84 / routeW,
            (MAP_BOTTOM - MAP_TOP) * 0.84 / routeH,
        ).toFloat().coerceIn(0.16f, 2.6f)

        val centerX = (minX + maxX) / 2.0
        val centerY = (minY + maxY) / 2.0
        // A little breathing room keeps the route stroke and marker clear of
        // the clip edges.
        val halfW = WIDTH / (2.0 * scale) + 32.0
        val halfH = (MAP_BOTTOM - MAP_TOP) / (2.0 * scale) + 32.0
        return MosaicFrame(
            zoom = zoom,
            scale = scale,
            centerX = centerX,
            centerY = centerY,
            tileX0 = floor((centerX - halfW) / 256.0).toInt(),
            tileY0 = floor((centerY - halfH) / 256.0).toInt(),
            tileX1 = floor((centerX + halfW) / 256.0).toInt(),
            tileY1 = floor((centerY + halfH) / 256.0).toInt(),
            routeSpanPx = max(routeW, routeH),
        )
    }

    private fun loadTile(context: Context, zoom: Int, x: Int, y: Int): Bitmap? {
        val world = 1 shl zoom
        val tileX = ((x % world) + world) % world
        val tileY = y.coerceIn(0, world - 1)
        val cache = File(context.cacheDir, "mapcache/$zoom").apply { mkdirs() }
        val file = File(cache, "${tileX}_$tileY.jpg")
        if (file.length() > 1_000) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()?.let { return it }
        }
        val url = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/" +
            "MapServer/tile/$zoom/$tileY/$tileX"
        val bitmap = runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 7_000
            connection.readTimeout = 7_000
            connection.setRequestProperty("User-Agent", "LunaWorksOut/1.0 (Android)")
            connection.inputStream.use { input ->
                BitmapFactory.decodeStream(
                    input,
                    null,
                    BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    },
                )
            }
        }.getOrNull()
        if (bitmap != null) {
            runCatching {
                val temp = File(cache, "${tileX}_$tileY.tmp")
                temp.outputStream().use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
                }
                temp.renameTo(file)
            }
        }
        return bitmap
    }

    private fun buildMarker(context: Context, type: String, gender: String): Bitmap {
        val size = 152
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        activityMarkerDrawable(context, type, gender, size)?.let { drawable ->
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
        }
        return bitmap
    }

    private fun lonToX(lon: Double, zoom: Int): Double =
        (lon + 180.0) / 360.0 * 256.0 * 2.0.pow(zoom)

    private fun latToY(lat: Double, zoom: Int): Double {
        val clamped = lat.coerceIn(-85.05112878, 85.05112878)
        val sinLat = sin(clamped * PI / 180.0)
        return (0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)) * 256.0 * 2.0.pow(zoom)
    }

}
