package com.novadrive.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceRequest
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.novadrive.data.source.starline.StarLineTrackPoint
import org.json.JSONArray
import org.json.JSONObject

/**
 * Geographic replay map for a StarLine track. Coordinates are numeric values
 * from the API, injected as JSON (never as executable user text). Leaflet and
 * OpenStreetMap tiles are loaded only while this screen is visible. The route
 * still has a separate Compose polyline fallback when the map cannot connect.
 */
@SuppressLint("SetJavaScriptEnabled")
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
    val routeJson = remember(validPoints) {
        JSONArray().apply {
            validPoints.forEach { point ->
                put(JSONArray().put(point.latitude).put(point.longitude))
            }
        }.toString()
    }
    val stopsJson = remember(validPoints) {
        JSONArray().apply {
            validPoints.forEachIndexed { index, point ->
                if (point.nodeType == "STOP") {
                    put(JSONArray().put(point.latitude).put(point.longitude).put(index).put(point.waitingTimeRaw ?: JSONObject.NULL))
                }
            }
        }.toString()
    }
    val html = remember(routeJson, stopsJson) { buildTrackMapHtml(routeJson, stopsJson) }
    var pageError by remember(routeJson) { mutableStateOf(false) }
    var webView by remember(routeJson) { mutableStateOf<WebView?>(null) }
    val currentSelectedIndex by rememberUpdatedState(selectedIndex.coerceIn(0, (validPoints.size - 1).coerceAtLeast(0)))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (validPoints.size < 2) {
            Text("Для карты нужно не менее двух корректных GPS-точек", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(270.dp),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(AndroidColor.rgb(235, 239, 242))
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                        settings.userAgentString = "${settings.userAgentString} NovaDrive/0.9.5 (Android; StarLine track replay)"
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
                                request?.isForMainFrame == true

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) pageError = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageError = false
                                view?.evaluateJavascript("window.novaSetSelected(${currentSelectedIndex});", null)
                            }
                        }
                        webView = this
                        loadDataWithBaseURL("https://novadrive.local/", html, "text/html", "UTF-8", null)
                    }
                },
                update = { view ->
                    webView = view
                    view.evaluateJavascript("if (window.novaSetSelected) window.novaSetSelected(${currentSelectedIndex});", null)
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.settings.javaScriptEnabled = false
                    view.removeAllViews()
                    view.destroy()
                    if (webView === view) webView = null
                }
            )
            LaunchedEffect(currentSelectedIndex, routeJson) {
                webView?.evaluateJavascript("if (window.novaSetSelected) window.novaSetSelected(${currentSelectedIndex});", null)
            }
            if (pageError) {
                Box(Modifier.fillMaxWidth().height(270.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                    Text("Карта недоступна без интернета. Схема GPS-трека остаётся ниже.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun buildTrackMapHtml(routeJson: String, stopsJson: String): String = """
<!doctype html>
<html><head><meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
<style>html,body,#map{height:100%;width:100%;margin:0;padding:0;background:#e8edf1} .leaflet-control-attribution{font-size:9px}</style>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
</head><body><div id="map"></div><script>
(function(){
 const coords = $routeJson;
 const stops = $stopsJson;
 if (!window.L || !coords || coords.length < 2) return;
 const map = L.map('map', {zoomControl:true, attributionControl:true});
 L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
   maxZoom:19, attribution:'&copy; OpenStreetMap contributors'
 }).addTo(map);
 const route = L.polyline(coords, {color:'#0878c9', weight:5, opacity:0.9}).addTo(map);
 L.circleMarker(coords[0], {radius:6,color:'#138b48',fillOpacity:1}).addTo(map).bindPopup('Начало маршрута');
 L.circleMarker(coords[coords.length-1], {radius:6,color:'#cf4b36',fillOpacity:1}).addTo(map).bindPopup('Конец маршрута');
 (stops || []).forEach(function(stop){
   const waiting = stop[3] == null ? '' : ' · значение waiting_time: ' + stop[3];
   L.circleMarker([stop[0], stop[1]], {radius:6,color:'#7653a6',fillColor:'#ffffff',fillOpacity:1,weight:3})
     .addTo(map).bindPopup('Остановка' + waiting);
 });
 const marker = L.circleMarker(coords[0], {radius:8,color:'#ffffff',weight:3,fillColor:'#f39c12',fillOpacity:1}).addTo(map);
 map.fitBounds(route.getBounds(), {padding:[18,18], maxZoom:16});
 window.novaSetSelected = function(index){
   const i = Math.max(0, Math.min(coords.length-1, Number(index)||0));
   marker.setLatLng(coords[i]);
 };
 setTimeout(function(){map.invalidateSize();}, 250);
})();
</script></body></html>
""".trimIndent()
