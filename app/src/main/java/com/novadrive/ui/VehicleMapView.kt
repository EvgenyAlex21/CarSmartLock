package com.novadrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment

/** Vehicle position map rendered from native OSM raster tiles (no external JS CDN). */
@Composable
fun VehicleMapView(
    latitude: Double,
    longitude: Double,
    modifier: Modifier = Modifier
) {
    val valid = latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0
    if (!valid) {
        Box(
            modifier = modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) { Text("Координаты пока недоступны", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    OsmTileMapView(
        points = listOf(OsmMapPoint(latitude, longitude)),
        selectedIndex = 0,
        recenterPoint = OsmMapPoint(latitude, longitude),
        modifier = modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(18.dp))
    )
}
