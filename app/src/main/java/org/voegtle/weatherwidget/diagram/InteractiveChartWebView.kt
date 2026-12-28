package org.voegtle.weatherwidget.diagram

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream

@SuppressLint("SetJavaScriptEnabled")
class InteractiveChartWebView(context: Context) : WebView(context) {
    private var initialScale = 0f
    private var currentScale = 0f
    private var renderedReported = false
    private var onRenderedCallback: (() -> Unit)? = null
    private var pendingPngCallback: ((ByteArray?) -> Unit)? = null
    private var lastLoadedKey: LoadKey? = null

    private val renderedFallbackRunnable = Runnable {
        Log.w(TAG, "Chart rendered via fallback timeout")
        markRendered()
    }

    private val pngExportTimeoutRunnable = Runnable {
        finishPngExport(captureWebViewFallbackPng())
    }

    private data class LoadKey(
        val htmlHash: Int,
        val htmlLength: Int,
        val updateCount: Int,
        val containerWidthPx: Int,
        val containerHeightPx: Int
    )

    val isZoomed: Boolean
        get() = initialScale > 0f && currentScale > initialScale * ZOOM_THRESHOLD_FACTOR

    init {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(Color.TRANSPARENT)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = false
        }

        addJavascriptInterface(ChartBridge(), BRIDGE_NAME)

        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    val msg = "${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                    when (consoleMessage.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> Log.e(TAG, "JS error: $msg")
                        ConsoleMessage.MessageLevel.WARNING -> Log.w(TAG, "JS warning: $msg")
                        else -> Log.d(TAG, "JS console: $msg")
                    }
                }
                return super.onConsoleMessage(consoleMessage)
            }
        }

        webViewClient = object : WebViewClient() {
            override fun onScaleChanged(view: WebView?, oldScale: Float, newScale: Float) {
                super.onScaleChanged(view, oldScale, newScale)
                if (initialScale <= 0f) {
                    initialScale = oldScale.takeIf { it > 0f } ?: newScale
                }
                currentScale = newScale
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!renderedReported) {
                    removeCallbacks(renderedFallbackRunnable)
                    postDelayed(renderedFallbackRunnable, RENDERED_FALLBACK_DELAY_MS)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                Log.e(
                    TAG,
                    "WebView error (${request?.url}, mainFrame=${request?.isForMainFrame}): ${error?.errorCode} ${error?.description}"
                )
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                Log.e(
                    TAG,
                    "WebView HTTP error (${request?.url}, mainFrame=${request?.isForMainFrame}): ${errorResponse?.statusCode} ${errorResponse?.reasonPhrase}"
                )
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return true
                val isAboutBlank = uri.toString() == "about:blank"
                val isGoogleDocs = uri.host.equals("docs.google.com", ignoreCase = true)
                return !(isAboutBlank || isGoogleDocs)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount > 1 || isZoomed) {
            parent?.requestDisallowInterceptTouchEvent(true)
        } else if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return super.onTouchEvent(event)
    }

    fun loadChartHtmlIfNeeded(
        rawHtml: String,
        updateCount: Int,
        containerWidthPx: Int,
        containerHeightPx: Int,
        onRendered: () -> Unit
    ) {
        val key = LoadKey(
            htmlHash = rawHtml.hashCode(),
            htmlLength = rawHtml.length,
            updateCount = updateCount,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx
        )
        if (lastLoadedKey == key) {
            return
        }
        lastLoadedKey = key
        loadChartHtml(rawHtml, containerWidthPx, containerHeightPx, onRendered)
    }

    fun loadChartHtml(
        rawHtml: String,
        containerWidthPx: Int,
        containerHeightPx: Int,
        onRendered: () -> Unit
    ) {
        initialScale = 0f
        currentScale = 0f
        renderedReported = false
        onRenderedCallback = onRendered
        removeCallbacks(renderedFallbackRunnable)

        val dimensions = InteractiveChartHtmlProcessor.extractDimensions(rawHtml)
        val viewportWidth = InteractiveChartHtmlProcessor.computeFitViewportWidth(
            chartWidth = dimensions.width,
            chartHeight = dimensions.height,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx
        )
        val preparedHtml = InteractiveChartHtmlProcessor.prepareHtmlForWebView(rawHtml, viewportWidth)

        loadDataWithBaseURL(
            InteractiveChartHtmlProcessor.GOOGLE_DOCS_BASE_URL,
            preparedHtml,
            "text/html",
            "UTF-8",
            InteractiveChartHtmlProcessor.GOOGLE_DOCS_BASE_URL
        )
    }

    fun exportHighResPng(onResult: (ByteArray?) -> Unit) {
        pendingPngCallback = onResult
        removeCallbacks(pngExportTimeoutRunnable)
        postDelayed(pngExportTimeoutRunnable, PNG_EXPORT_TIMEOUT_MS)

        try {
            evaluateJavascript(
                "if (typeof window.exportChartAsPng === 'function') { window.exportChartAsPng(2); } " +
                    "else if (window.$BRIDGE_NAME && typeof window.$BRIDGE_NAME.onPngExported === 'function') { window.$BRIDGE_NAME.onPngExported(''); }",
                null
            )
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to invoke JS chart export", e)
            finishPngExport(captureWebViewFallbackPng())
        }
    }

    fun release() {
        removeCallbacks(renderedFallbackRunnable)
        removeCallbacks(pngExportTimeoutRunnable)
        onRenderedCallback = null
        pendingPngCallback = null
        stopLoading()
        removeJavascriptInterface(BRIDGE_NAME)
        destroy()
    }

    private fun markRendered() {
        if (renderedReported) return
        renderedReported = true
        removeCallbacks(renderedFallbackRunnable)
        onRenderedCallback?.invoke()
    }

    private fun finishPngExport(pngBytes: ByteArray?) {
        val callback = pendingPngCallback ?: return
        pendingPngCallback = null
        removeCallbacks(pngExportTimeoutRunnable)
        callback(pngBytes)
    }

    private fun captureWebViewFallbackPng(): ByteArray? {
        if (width <= 0 || height <= 0) {
            return null
        }
        return try {
            val bitmap = createBitmap(width, height)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            draw(canvas)
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Fallback WebView PNG capture failed", e)
            null
        }
    }

    private inner class ChartBridge {
        @JavascriptInterface
        fun onChartRendered() {
            Log.d(TAG, "Chart rendered via JS bridge")
            post {
                markRendered()
            }
        }

        @JavascriptInterface
        fun onPngExported(base64: String?) {
            post {
                val decoded = if (!base64.isNullOrBlank()) {
                    try {
                        Base64.decode(base64, Base64.DEFAULT)
                    } catch (e: IllegalArgumentException) {
                        Log.e(TAG, "Failed to decode exported PNG", e)
                        null
                    }
                } else {
                    null
                }
                finishPngExport(decoded ?: captureWebViewFallbackPng())
            }
        }
    }

    companion object {
        private const val TAG = "InteractiveChartWebView"
        private const val BRIDGE_NAME = "AndroidChartBridge"
        private const val ZOOM_THRESHOLD_FACTOR = 1.05f
        private const val RENDERED_FALLBACK_DELAY_MS = 5_000L
        private const val PNG_EXPORT_TIMEOUT_MS = 3_000L
    }
}

@Composable
fun InteractiveChart(
    diagramId: DiagramEnum,
    html: String,
    updateCount: Int,
    placeHolderId: Int,
    onWebViewReady: (InteractiveChartWebView) -> Unit,
    onWebViewReleased: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isChartRendered by remember(diagramId, html, updateCount) { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = constraints.maxWidth
        val containerHeightPx = constraints.maxHeight

        AndroidView(
            factory = { context ->
                InteractiveChartWebView(context).also { webView ->
                    onWebViewReady(webView)
                }
            },
            update = { webView ->
                webView.loadChartHtmlIfNeeded(
                    rawHtml = html,
                    updateCount = updateCount,
                    containerWidthPx = containerWidthPx,
                    containerHeightPx = containerHeightPx,
                    onRendered = { isChartRendered = true }
                )
            },
            onRelease = { webView ->
                webView.release()
                onWebViewReleased()
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!isChartRendered) {
            Image(
                painter = painterResource(id = placeHolderId),
                contentDescription = diagramId.toString(),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}
