package com.carsmartlock.ui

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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sinh

data class OsmMapPoint(val latitude: Double, val longitude: Double)

private fun fitMapToRoute(map: MapView, points: List<GeoPoint>, paddingPx: Int) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        map.controller.setZoom(15.5)
        map.controller.setCenter(points.first())
        map.invalidate()
        return
    }

    val north = points.maxOf { it.latitude }.coerceIn(-85.05112878, 85.05112878)
    val south = points.minOf { it.latitude }.coerceIn(-85.05112878, 85.05112878)
    val east = points.maxOf { it.longitude }
    val west = points.minOf { it.longitude }
    val lonSpan = max((east - west) / 360.0, 1e-9)

    fun mercatorY(latitude: Double): Double {
        val radians = Math.toRadians(latitude.coerceIn(-85.05112878, 85.05112878))
        val sine = sin(radians)
        return 0.5 - ln((1.0 + sine) / (1.0 - sine)) / (4.0 * PI)
    }

    val northY = mercatorY(north)
    val southY = mercatorY(south)
    val ySpan = max(abs(southY - northY), 1e-9)
    val viewportWidth = (map.width - paddingPx * 2).coerceAtLeast(1).toDouble()
    val viewportHeight = (map.height - paddingPx * 2).coerceAtLeast(1).toDouble()
    val zoomX = log2(viewportWidth / (256.0 * lonSpan))
    val zoomY = log2(viewportHeight / (256.0 * ySpan))
    val zoom = (min(zoomX, zoomY) - 0.35).coerceIn(3.0, 19.0)

    val centerY = (northY + southY) / 2.0
    val centerLatitude = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * centerY))))
    val centerLongitude = (west + east) / 2.0
    map.controller.setZoom(zoom)
    map.controller.setCenter(GeoPoint(centerLatitude, centerLongitude))
    map.invalidate()
}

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

                    val configuration = Configuration.getInstance()
                    configuration.load(
                        context,
                        context.getSharedPreferences("carsmartlock_osmdroid", Context.MODE_PRIVATE)
                    )
                    val cacheRoot = File(context.filesDir, "osmdroid")
                    val tileCache = File(cacheRoot, "tiles")
                    cacheRoot.mkdirs()
                    tileCache.mkdirs()
                    configuration.osmdroidBasePath = cacheRoot
                    configuration.osmdroidTileCache = tileCache

                    configuration.tileDownloadThreads = 2.toShort()
                    val appVersion = runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    configuration.userAgentValue = appVersion?.let {
                        "${context.packageName}/$it (Android)"
                    } ?: "${context.packageName}/${configuration.normalizedUserAgent} (Android)"

                    MapView(context).apply {
                        mapView = this
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        setBuiltInZoomControls(true)

                        setOnTouchListener { view, event ->
                            when (event.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN,
                                android.view.MotionEvent.ACTION_MOVE ->
                                    view.parent?.requestDisallowInterceptTouchEvent(true)
                                android.view.MotionEvent.ACTION_UP,
                                android.view.MotionEvent.ACTION_CANCEL ->
                                    view.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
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

                            map.tag = routeSignature
                            map.post {
                                if (map.isAttachedToWindow && map.tag == routeSignature) fitMapToRoute(map, geoPoints, 56)
                            }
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
