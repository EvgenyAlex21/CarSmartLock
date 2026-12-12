package com.novadrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    val validPoints = points.filter { it.latitude.isFinite() && it.longitude.isFinite() &&
        it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
    Box(
        modifier = modifier.fillMaxWidth().height(270.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (validPoints.size < 2) {
            Text("Для карты нужно не менее двух корректных GPS-точек", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            OsmTileMapView(
                points = validPoints.map { OsmMapPoint(it.latitude, it.longitude) },
                selectedIndex = selectedIndex.coerceIn(0, validPoints.lastIndex),
                modifier = Modifier.fillMaxWidth().height(270.dp)
            )
        }
    }
}
