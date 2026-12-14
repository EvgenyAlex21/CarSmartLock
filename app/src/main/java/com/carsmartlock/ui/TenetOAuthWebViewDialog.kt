package com.carsmartlock.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carsmartlock.data.source.tenet.TenetOAuthClient

@Composable
fun TenetOAuthWebViewDialog(
    authUri: Uri,
    onRedirect: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val progress = remember { mutableStateOf(0) }
    val error = remember { mutableStateOf<String?>(null) }
    val hostRef = remember { mutableStateOf<TenetAuthWebViewHost?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsIconBadge(Icons.Outlined.Security, size = 40.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Вход в TENET ID", style = MaterialTheme.typography.titleMedium)
                        Text("Защищённая страница авторизации", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }
                if (progress.value in 0..99) {
                    LinearProgressIndicator(
                        progress = { progress.value / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error.value?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        TenetAuthWebViewHost(
                            appContext = context,
                            authUri = authUri,
                            onRedirect = onRedirect,
                            onError = { error.value = it },
                            onProgress = { progress.value = it }
                        ).also { hostRef.value = it }
                    }
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            hostRef.value?.dispose()
            hostRef.value = null
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private class TenetAuthWebViewHost(
    private val appContext: Context,
    authUri: Uri,
    private val onRedirect: (Uri) -> Unit,
    private val onError: (String) -> Unit,
    private val onProgress: (Int) -> Unit
) : FrameLayout(appContext) {
    private val popups = linkedSetOf<WebView>()
    private var callbackHandled = false
    private val mainWebView = WebView(appContext)
    private var disposed = false

    init {
        setBackgroundColor(android.graphics.Color.WHITE)
        addView(
            mainWebView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        configureWebView(mainWebView)
        mainWebView.loadUrl(authUri.toString())
    }

    private fun configureWebView(webView: WebView) {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            loadsImagesAutomatically = true
        }
        webView.isVerticalScrollBarEnabled = true
        webView.isHorizontalScrollBarEnabled = false
        webView.setBackgroundColor(android.graphics.Color.WHITE)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                onProgress(newProgress.coerceIn(0, 100))
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message
            ): Boolean {
                if (callbackHandled || disposed) return false
                val popup = WebView(appContext)
                configureWebView(popup)
                popups += popup
                addView(
                    popup,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: run {
                    removePopup(popup)
                    return false
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) {
                if (window !== mainWebView) removePopup(window)
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                return handleTopLevelNavigation(request.url)
            }

            @Deprecated("Deprecated in Android WebView; retained for older navigation callbacks")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                handleTopLevelNavigation(Uri.parse(url))

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                runCatching { Uri.parse(url) }.getOrNull()?.let { uri ->
                    if (TenetOAuthClient.isRedirectUrl(uri.toString())) handleTopLevelNavigation(uri)
                }
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                onError("Защищённое соединение с TENET ID не установлено. Проверь дату, время и подключение к интернету.")
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    onError("Не удалось загрузить страницу TENET ID (${error.errorCode}): ${error.description}")
                }
            }
        }
    }

    private fun handleTopLevelNavigation(uri: Uri): Boolean {
        if (callbackHandled) return true
        if (TenetOAuthClient.isRedirectUrl(uri.toString())) {
            callbackHandled = true
            onRedirect(uri)
            return true
        }
        val scheme = uri.scheme.orEmpty()
        if (!scheme.equals("https", ignoreCase = true) && !scheme.equals("about", ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun removePopup(webView: WebView) {
        popups.remove(webView)
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.webChromeClient = null
        webView.webViewClient = WebViewClient()
        webView.destroy()
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        mainWebView.stopLoading()
        mainWebView.webChromeClient = null
        mainWebView.webViewClient = WebViewClient()
        (mainWebView.parent as? ViewGroup)?.removeView(mainWebView)
        mainWebView.destroy()
        popups.toList().forEach(::removePopup)
    }
}
