package dev.luna.worksout.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.luna.worksout.data.Profile
import dev.luna.worksout.model.RouteMath
import dev.luna.worksout.model.TrackPoint
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * Esri's World Imagery is the satellite layer the journey view uses. Tiles are
 * cached by osmdroid like the street map, so a route you have already watched
 * still plays offline.
 */
private object SatelliteTiles : OnlineTileSourceBase(
    "EsriWorldImagery",
    0,
    19,
    256,
    "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
    "© Esri, Maxar, Earthstar Geographics",
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val zoom = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return baseUrl + zoom + "/" + y + "/" + x
    }
}

/**
 * A real OpenStreetMap view with the recorded line on top. Tiles come from
 * OSM (or Esri when [satellite] is true); the app keeps a small cache so a
 * repeated route still draws offline.
 *
 * [progress] draws only the first fraction of the route, which lets the
 * detail screen replay the journey like a map animation. [markerPoint] is the
 * moving dot at the head of that line.
 */
@Composable
fun RouteMap(
    points: List<TrackPoint>,
    modifier: Modifier = Modifier,
    follow: Boolean = false,
    initialZoom: Double = 16.0,
    satellite: Boolean = false,
    progress: Float = 1f,
    markerPoint: TrackPoint? = null,
    markerType: String? = null,
    gender: String = Profile.GENDER_MAN,
    mapBearing: Double = 0.0,
    headingUp: Boolean = false,
    centerMarker: Boolean = false,
    precomputedDistances: DoubleArray? = null,
    attributionPaddingBottom: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setUseDataConnection(true)
            controller.setZoom(initialZoom)
            controller.setCenter(
                points.firstOrNull()?.let { GeoPoint(it.lat, it.lon) }
                    ?: GeoPoint(52.3676, 4.9041),
            )
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    val route = remember(mapView) {
        Polyline().apply {
            outlinePaint.color = 0xFF54C8F2.toInt()
            outlinePaint.strokeWidth = 11f
            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
            isGeodesic = true
        }.also { mapView.overlays.add(it) }
    }
    // The full route stays visible but quiet while the bright line follows the
    // play head, so the journey still reads as a whole.
    val ghost = remember(mapView) {
        Polyline().apply {
            outlinePaint.color = 0x66FFFFFF
            outlinePaint.strokeWidth = 6f
            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
            isGeodesic = true
        }.also { mapView.overlays.add(0, it) }
    }
    val ghostPoints = remember(mapView) { arrayOfNulls<List<TrackPoint>>(1) }
    val marker = remember(mapView) {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setIcon(headMarkerIcon(context))
            setOnMarkerClickListener { _, _ -> true }
            mapView.overlays.add(this)
            isEnabled = false
        }
    }
    // The activity artwork only changes when the workout type or profile does.
    val markerArt = remember(mapView) { arrayOfNulls<String>(1) }
    val markerSizePx = (46 * context.resources.displayMetrics.density).toInt()
    // Fit the route once, then leave the map alone so the user can pan and zoom.
    val fitted = remember(mapView) { booleanArrayOf(false) }
    // osmdroid's zoomToBoundingBox hangs forever in Projection.getCloserPixel if
    // the MapView has no measured size yet (the AndroidView update block runs on
    // attach, before the first layout). Wait until we know the size.
    var laidOut by remember(mapView) { mutableStateOf(false) }
    // Only swap the tile layer when the mode actually changes; doing it every
    // animation frame would restart tile downloads.
    val satelliteApplied = remember(mapView) { booleanArrayOf(false) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) laidOut = true
                },
            update = { view ->
                val source = if (satellite) SatelliteTiles else TileSourceFactory.MAPNIK
                if (satellite != satelliteApplied[0]) {
                    view.setTileSource(source)
                    satelliteApplied[0] = satellite
                }
                val drawn = pointsUpTo(points, progress, precomputedDistances)
                route.setPoints(geoPointsFor(drawn))
                if (progress < 1f && points.size >= 2) {
                    if (ghostPoints[0] !== points) {
                        ghost.setPoints(geoPointsFor(points))
                        ghostPoints[0] = points
                    }
                    ghost.isEnabled = true
                } else {
                    ghost.isEnabled = false
                }

                if (markerType != null) {
                    val key = "$markerType:$gender"
                    if (markerArt[0] != key) {
                        marker.icon = android.graphics.drawable.BitmapDrawable(
                            context.resources,
                            activityMarkerBitmap(context, markerType, gender, markerSizePx),
                        )
                        markerArt[0] = key
                    }
                }
                // Marker.setRotation is applied on top of the map rotation.
                // Zero keeps the artwork upright no matter which way the map
                // is turned, which is what the heading-up player needs.
                marker.rotation = 0f

                val head = markerPoint ?: drawn.lastOrNull()
                if (head != null) {
                    marker.isEnabled = true
                    marker.position = GeoPoint(head.lat, head.lon)
                } else {
                    marker.isEnabled = false
                }

                // Heading-up: osmdroid expects the inverse of the travel
                // bearing so the direction of travel points at the top.
                val desired = if (headingUp) (-mapBearing).toFloat() else 0f
                var delta = (desired - view.mapOrientation) % 360f
                if (delta > 180f) delta -= 360f
                if (delta < -180f) delta += 360f
                if (kotlin.math.abs(delta) > 0.7f) {
                    view.setMapOrientation(view.mapOrientation + delta)
                }

                if (points.isNotEmpty()) {
                    when {
                        // Playback keeps the moving head in the middle of the
                        // screen. The map is already rotated heading-up.
                        centerMarker && head != null -> {
                            val moved = RouteMath.distanceM(
                                view.mapCenter.latitude,
                                view.mapCenter.longitude,
                                head.lat,
                                head.lon,
                            )
                            if (moved > 0.8) {
                                view.controller.setCenter(GeoPoint(head.lat, head.lon))
                            }
                        }
                        // During playback the map follows the dot but keeps the
                        // zoom that was fitted to the whole journey.
                        follow && head != null -> {
                            val moved = RouteMath.distanceM(
                                view.mapCenter.latitude,
                                view.mapCenter.longitude,
                                head.lat,
                                head.lon,
                            )
                            if (moved > 12.0) {
                                view.controller.setCenter(GeoPoint(head.lat, head.lon))
                            }
                        }
                        // Only fit after layout: before that the view is 0x0 and
                        // osmdroid's pixel projection loops without progress.
                        !fitted[0] && points.size >= 2 && laidOut && view.width > 0 && view.height > 0 -> {
                            fitted[0] = true
                            view.zoomToBoundingBox(
                                BoundingBox.fromGeoPoints(points.map { GeoPoint(it.lat, it.lon) }),
                                true,
                                72,
                            )
                        }
                        !fitted[0] && points.size == 1 -> {
                            fitted[0] = true
                            view.controller.setCenter(GeoPoint(points.first().lat, points.first().lon))
                            view.controller.setZoom(initialZoom)
                        }
                    }
                }
                view.invalidate()
            },
        )
        // Tile sources ask for visible attribution.
        Text(
            text = if (satellite) "Imagery © Esri, Maxar" else "© OpenStreetMap contributors",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 0.dp, bottom = attributionPaddingBottom)
                .background(Color(0xB306070C))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color(0xCCFFFFFF),
            fontSize = 8.sp,
        )
    }
}

/** The part of [points] up to [progress] (0..1), ending with an interpolated head. */
private fun pointsUpTo(
    points: List<TrackPoint>,
    progress: Float,
    precomputed: DoubleArray? = null,
): List<TrackPoint> {
    if (points.isEmpty()) return emptyList()
    if (progress >= 1f) return points
    if (progress <= 0f) return points.take(1)
    val distances: List<Double> = precomputed?.takeIf { it.size == points.size }?.asList()
        ?: RouteMath.cumulativeDistances(points)
    val total = distances.lastOrNull() ?: 0.0
    if (total <= 0.0) return points.take(1)
    val target = total * progress.coerceIn(0f, 1f)
    val out = ArrayList<TrackPoint>()
    for (i in points.indices) {
        // The distance table is monotonic, so stop at the play head.
        if (distances[i] > target) break
        out += points[i]
    }
    val head = RouteMath.positionAtDistance(points, target, distances)
    if (head != null) out += head
    return out
}

/**
 * osmdroid wants a list of GeoPoints. Very long tracks are thinned so the
 * playback animation does not allocate tens of thousands of objects per frame.
 */
internal fun geoPointsFor(points: List<TrackPoint>): List<GeoPoint> {
    if (points.size <= 1_500) {
        return points.map { GeoPoint(it.lat, it.lon) }
    }
    val step = points.size / 1_500 + 1
    val out = ArrayList<GeoPoint>(points.size / step + 2)
    var index = 0
    while (index < points.size) {
        val point = points[index]
        out += GeoPoint(point.lat, point.lon)
        index += step
    }
    val last = points.last()
    if (out.last().latitude != last.lat || out.last().longitude != last.lon) {
        out += GeoPoint(last.lat, last.lon)
    }
    return out
}

private fun headMarkerIcon(context: Context): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (20 * density).toInt().coerceAtLeast(28)
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0xFF54C8F2.toInt())
        setStroke((3.5f * density).toInt().coerceAtLeast(4), android.graphics.Color.WHITE)
        setSize(size, size)
    }
}
