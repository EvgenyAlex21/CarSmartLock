package com.novadrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.novadrive.data.source.starline.StarLineTrackPoint

/** GPS route replay using OSM raster tiles and an in-app SVG route overlay. */
@Composable
fun StarLineTrackMapView(
    points: List<StarLineTrackPoint>,
    selectedIndex: Int,
    modifier: Modifier = Modifier
) {
    val validPoints = remember(points) {
        points.filter { it.latitude.isFinite() && it.longitude.isFinite() &&
            it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
    }
    Box(
        modifier = modifier.fillMaxWidth().height(270.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (validPoints.size < 2) {
            Text("Для карты нужно не менее двух корректных GPS-точек", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            // Large GPS days can contain thousands of samples. Keep every sample for
            // replay, but draw a bounded polyline so Android does not spend a long
            // frame rebuilding thousands of native map overlays after each slider move.
            val routeForDrawing = remember(validPoints) {
                val maximum = 1_200
                if (validPoints.size <= maximum) validPoints
                else {
                    val stride = kotlin.math.ceil((validPoints.size - 1).toDouble() / (maximum - 1)).toInt().coerceAtLeast(1)
                    validPoints.filterIndexed { index, _ -> index == 0 || index == validPoints.lastIndex || index % stride == 0 }
                }
            }
            val selected = validPoints[selectedIndex.coerceIn(0, validPoints.lastIndex)]
            val mapPoints = remember(routeForDrawing) { routeForDrawing.map { OsmMapPoint(it.latitude, it.longitude) } }
            OsmTileMapView(
                points = mapPoints,
                selectedIndex = 0,
                selectedPoint = OsmMapPoint(selected.latitude, selected.longitude),
                recenterPoint = OsmMapPoint(selected.latitude, selected.longitude),
                modifier = Modifier.fillMaxWidth().height(270.dp)
            )
        }
    }
}
