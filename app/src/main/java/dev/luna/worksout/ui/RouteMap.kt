package dev.luna.worksout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.luna.worksout.model.TrackPoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline

/**
 * A real OpenStreetMap view with the recorded line on top. Tiles come from
 * OSM; the app keeps a small cache so a repeated route still draws offline.
 */
@Composable
fun RouteMap(
    points: List<TrackPoint>,
    modifier: Modifier = Modifier,
    follow: Boolean = false,
    initialZoom: Double = 16.0,
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setUseDataConnection(true)
            controller.setZoom(initialZoom)
            controller.setCenter(GeoPoint(52.3676, 4.9041))
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    val route = remember(mapView) {
        Polyline().apply {
            outlinePaint.color = 0xFF54C8F2.toInt()
            outlinePaint.strokeWidth = 9f
            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
            isGeodesic = true
        }.also { mapView.overlays.add(it) }
    }
    // Fit the route once, then leave the map alone so the user can pan and zoom.
    val fitted = remember(mapView) { booleanArrayOf(false) }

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
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                val geoPoints = points.map { GeoPoint(it.lat, it.lon) }
                route.setPoints(geoPoints)
                if (geoPoints.isNotEmpty()) {
                    val last = geoPoints.last()
                    when {
                        follow -> {
                            val moved = dev.luna.worksout.model.RouteMath.distanceM(
                                view.mapCenter.latitude,
                                view.mapCenter.longitude,
                                last.latitude,
                                last.longitude,
                            )
                            if (moved > 8.0) {
                                view.controller.setCenter(last)
                            }
                        }
                        !fitted[0] && geoPoints.size >= 2 -> {
                            fitted[0] = true
                            view.zoomToBoundingBox(BoundingBox.fromGeoPoints(geoPoints), true, 72)
                        }
                        !fitted[0] -> {
                            fitted[0] = true
                            view.controller.setCenter(geoPoints.first())
                            view.controller.setZoom(initialZoom)
                        }
                    }
                }
                view.invalidate()
            },
        )
        // OpenStreetMap's tile policy asks for visible attribution.
        Text(
            text = "© OpenStreetMap contributors",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .background(Color(0xB306070C))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color(0xCCFFFFFF),
            fontSize = 8.sp,
        )
    }
}
