package com.novadrive.ui

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import java.io.File
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * Native OSM map. OSMdroid owns tile loading, caching, retry and gestures; this
 * avoids the blank WebView canvas that occurred with the hand-written JS tile layer.
 * Requests stay limited to the visible viewport and use an identifying User-Agent.
 */
data class OsmMapPoint(val latitude: Double, val longitude: Double)

@Composable
fun OsmTileMapView(
    points: List<OsmMapPoint>,
    selectedIndex: Int = 0,
    modifier: Modifier = Modifier,
    selectedPoint: OsmMapPoint? = null,
    recenterPoint: OsmMapPoint? = null
) {
    val validPoints = remember(points) {
        points.filter {
            it.latitude.isFinite() && it.longitude.isFinite() &&
                it.latitude in -85.05112878..85.05112878 && it.longitude in -180.0..180.0
        }
    }
    val geoPoints = remember(validPoints) { validPoints.map { GeoPoint(it.latitude, it.longitude) } }
    val routeSignature = remember(validPoints) { validPoints.joinToString(";") { "${it.latitude},${it.longitude}" } }
    val safeIndex = selectedIndex.coerceIn(0, (validPoints.size - 1).coerceAtLeast(0))

    val lifecycleOwner = LocalLifecycleOwner.current
    var mapView by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observedMap = mapView
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> observedMap?.onResume()
                Lifecycle.Event.ON_PAUSE -> observedMap?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (validPoints.isEmpty()) {
            Text("Координаты маршрута недоступны", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    // Initialize osmdroid with app-private writable cache paths. This is
                    // important on recent Android versions where shared external storage
                    // is scoped and the default cache discovery can silently fail.
                    val configuration = Configuration.getInstance()
                    configuration.load(
                        context,
                        context.getSharedPreferences("novadrive_osmdroid", Context.MODE_PRIVATE)
                    )
                    val cacheRoot = File(context.filesDir, "osmdroid")
                    val tileCache = File(cacheRoot, "tiles")
                    cacheRoot.mkdirs()
                    tileCache.mkdirs()
                    configuration.osmdroidBasePath = cacheRoot
                    configuration.osmdroidTileCache = tileCache
                    // MAPNIK's OSM tile policy allows at most two concurrent requests
                    // and requires an identifying, non-generic application User-Agent.
                    configuration.tileDownloadThreads = 2.toShort()
                    configuration.userAgentValue = configuration.normalizedUserAgent
                        ?: "${context.packageName}/40"

                    MapView(context).apply {
                        mapView = this
                        setTileSource(TileSourceFactory.MAPNIK) // HTTPS: tile.openstreetmap.org
                        setMultiTouchControls(true)
                        setBuiltInZoomControls(true)
                        // The map lives inside a Compose LazyColumn. Ask the parent
                        // not to intercept the gesture while the finger is on the map,
                        // otherwise vertical pans scroll the whole screen instead.
                        setOnTouchListener { view, event ->
                            when (event.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN,
                                android.view.MotionEvent.ACTION_MOVE ->
                                    view.parent?.requestDisallowInterceptTouchEvent(true)
                                android.view.MotionEvent.ACTION_UP,
                                android.view.MotionEvent.ACTION_CANCEL ->
                                    view.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false // Let osmdroid process pan, pinch and tap itself.
                        }
                        setUseDataConnection(true)
                        setTilesScaledToDpi(true)
                        setBackgroundColor(AndroidColor.rgb(224, 232, 236))
                        controller.setZoom(15.5)
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            onResume()
                        }
                    }
                },
                update = { map ->
                    val selection = selectedPoint?.takeIf {
                        it.latitude.isFinite() && it.longitude.isFinite() &&
                            it.latitude in -85.05112878..85.05112878 && it.longitude in -180.0..180.0
                    }?.let { GeoPoint(it.latitude, it.longitude) } ?: geoPoints[safeIndex]
                    val oldSignature = map.tag as? String

                    fun addMarker(point: GeoPoint, title: String) {
                        val marker = Marker(map).apply {
                            position = point
                            this.title = title
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        map.overlays.add(marker)
                    }

                    if (oldSignature != routeSignature) {
                        map.overlays.clear()
                        if (geoPoints.size > 1) {
                            val route = Polyline(map).apply {
                                setPoints(geoPoints)
                                outlinePaint.color = AndroidColor.rgb(8, 151, 129)
                                outlinePaint.strokeWidth = 7f
                                outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                                outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                            }
                            map.overlays.add(route)
                            addMarker(geoPoints.first(), "Начало маршрута")
                            if (geoPoints.size > 2) addMarker(geoPoints.last(), "Конец маршрута")
                            val north = geoPoints.maxOf { it.latitude }
                            val south = geoPoints.minOf { it.latitude }
                            val east = geoPoints.maxOf { it.longitude }
                            val west = geoPoints.minOf { it.longitude }
                            val bounds = org.osmdroid.util.BoundingBox(north, east, south, west)
                            runCatching { map.zoomToBoundingBox(bounds, true, 56) }
                                .onFailure { map.controller.setCenter(selection) }
                        } else {
                            map.controller.setZoom(15.5)
                            map.controller.setCenter(selection)
                        }
                        map.tag = routeSignature
                    }

                    if (geoPoints.size == 1) {
                        if (oldSignature == routeSignature && map.overlays.none { it is Marker && it.title == "Автомобиль" }) {
                            addMarker(selection, "Автомобиль")
                        } else if (oldSignature != routeSignature) {
                            addMarker(selection, "Автомобиль")
                        }
                    } else {
                        map.overlays.removeAll { it is Marker && it.title == "Выбранная точка" }
                        addMarker(selection, "Выбранная точка")
                    }
                    // Do not recenter on every Compose recomposition: that would make
                    // manual pan/zoom feel broken while the GPS coordinate is unchanged.
                    map.invalidate()
                },
                onRelease = { map ->
                    map.onPause()
                    map.onDetach()
                    if (mapView === map) mapView = null
                }
            )
            if (recenterPoint != null && recenterPoint.latitude.isFinite() && recenterPoint.longitude.isFinite() &&
                recenterPoint.latitude in -85.05112878..85.05112878 && recenterPoint.longitude in -180.0..180.0
            ) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 5.dp
                ) {
                    IconButton(onClick = {
                        mapView?.let { map ->
                            map.controller.setZoom(15.5)
                            map.controller.setCenter(GeoPoint(recenterPoint.latitude, recenterPoint.longitude))
                            map.invalidate()
                        }
                    }) {
                        Icon(Icons.Filled.MyLocation, contentDescription = "Вернуться к автомобилю", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text(
                "© OpenStreetMap contributors",
                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                color = Color(0xFF29343B),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
