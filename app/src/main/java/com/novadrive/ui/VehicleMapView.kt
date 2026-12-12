package com.novadrive.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

/**
 * In-app OpenStreetMap embed. We load OSM as the top-level WebView page instead of loading
 * HTML from a null/opaque origin and fetching Leaflet from a third-party CDN. This avoids
 * the blank-map failure seen in 0.6.5 when the external script/style request is blocked.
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
    val mapUrl = remember(signature) {
        val minLon = String.format(Locale.US, "%.7f", (longitude - 0.012).coerceAtLeast(-180.0))
        val maxLon = String.format(Locale.US, "%.7f", (longitude + 0.012).coerceAtMost(180.0))
        val minLat = String.format(Locale.US, "%.7f", (latitude - 0.008).coerceAtLeast(-85.0))
        val maxLat = String.format(Locale.US, "%.7f", (latitude + 0.008).coerceAtMost(85.0))
        "https://www.openstreetmap.org/export/embed.html?bbox=$minLon%2C$minLat%2C$maxLon%2C$maxLat&layer=mapnik&marker=$lat%2C$lon"
    }
    var loadError by remember(signature) { mutableStateOf(false) }
    var isLoading by remember(signature) { mutableStateOf(true) }
    var reloadCounter by remember(signature) { mutableStateOf(0) }
    val reportLoadState by rememberUpdatedState<(Boolean, Boolean) -> Unit>({ loading, failed ->
        isLoading = loading
        loadError = failed
    })
    val webViewKey = "$signature:$reloadCounter"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(AndroidColor.rgb(18, 30, 40))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = "${settings.userAgentString} NovaDrive/0.8.3 (Android; embedded vehicle map)"
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            reportLoadState(true, false)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            reportLoadState(false, false)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: android.webkit.WebResourceRequest?,
                            error: android.webkit.WebResourceError?
                        ) {
                            val failedUrl = request?.url?.toString().orEmpty()
                            if (request?.isForMainFrame == true || failedUrl.contains("tile.openstreetmap.org", ignoreCase = true)) {
                                reportLoadState(false, true)
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: android.webkit.WebResourceRequest?,
                            errorResponse: android.webkit.WebResourceResponse?
                        ) {
                            val failedUrl = request?.url?.toString().orEmpty()
                            val isMapResource = request?.isForMainFrame == true ||
                                failedUrl.contains("tile.openstreetmap.org", ignoreCase = true)
                            if (isMapResource && (errorResponse?.statusCode ?: 200) >= 400) {
                                reportLoadState(false, true)
                            }
                        }
                    }
                    tag = webViewKey
                    loadUrl(mapUrl)
                }
            },
            update = { webView ->
                if (webView.tag != webViewKey) {
                    webView.tag = webViewKey
                    loadError = false
                    isLoading = true
                    webView.loadUrl(mapUrl)
                }
            },
            onRelease = { webView ->
                webView.stopLoading()
                // WebViewClient/WebChromeClient properties are non-null in this SDK typing;
                // stop JS work and destroy the view instead of assigning null.
                webView.settings.javaScriptEnabled = false
                webView.removeAllViews()
                webView.destroy()
            }
        )

        if (isLoading && !loadError) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)),
                contentAlignment = Alignment.Center
            ) {
                Text("Загрузка карты OpenStreetMap…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (loadError) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.layout.Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text("Не удалось загрузить карту OpenStreetMap", color = MaterialTheme.colorScheme.onSurface)
                    OutlinedButton(
                        onClick = { loadError = false; reloadCounter += 1 },
                        modifier = Modifier.padding(top = 8.dp)
                    ) { Text("Повторить загрузку") }
                }
            }
        }
    }
}
