package com.novadrive.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

/**
 * Embedded OpenStreetMap view. Coordinates are numeric values from StarLine,
 * never interpolated from arbitrary server strings. No JS bridge is exposed.
 */
@SuppressLint("SetJavaScriptEnabled")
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
            modifier = modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text("Координаты пока недоступны", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val lat = String.format(Locale.US, "%.7f", latitude)
    val lon = String.format(Locale.US, "%.7f", longitude)
    val signature = "$lat,$lon"

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(18.dp)),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(AndroidColor.rgb(18, 30, 40))
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.userAgentString = "NovaDrive/0.6.0 (Android; personal vehicle dashboard)"
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                tag = signature
                loadDataWithBaseURL(
                    null,
                    mapHtml(lat, lon),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { webView ->
            if (webView.tag != signature) {
                webView.tag = signature
                webView.loadDataWithBaseURL(
                    null,
                    mapHtml(lat, lon),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = null
            webView.removeAllViews()
            webView.destroy()
        }
    )
}

private fun mapHtml(latitude: String, longitude: String): String = """
<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<style>
html, body, #map { height:100%; width:100%; margin:0; padding:0; background:#142330; }
.leaflet-control-attribution { font-size:9px !important; }
.leaflet-container { font-family: sans-serif; }
.nd-marker { width:22px; height:22px; border-radius:50% 50% 50% 0; transform:rotate(-45deg); background:#70e4c1; border:3px solid #10232e; box-shadow:0 2px 8px #0008; }
.nd-marker:after { content:''; display:block; width:6px; height:6px; margin:5px; border-radius:50%; background:#10232e; }
</style>
</head>
<body>
<div id="map"></div>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<script>
(function() {
  const lat = $latitude;
  const lon = $longitude;
  const map = L.map('map', { zoomControl: true, attributionControl: true, scrollWheelZoom: false }).setView([lat, lon], 16);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
  }).addTo(map);
  const icon = L.divIcon({ className: '', html: '<div class="nd-marker"></div>', iconSize: [22,22], iconAnchor: [11,22] });
  L.marker([lat, lon], { icon: icon }).addTo(map).bindPopup('Последнее местоположение StarLine');
  setTimeout(function(){ map.invalidateSize(); }, 250);
})();
</script>
</body>
</html>
""".trimIndent()
