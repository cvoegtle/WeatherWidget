package org.voegtle.weatherwidget.diagram

import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class DiagramFetcher {

    fun fetchInteractiveHtml(diagramId: DiagramEnum): String? {
        return try {
            fetchOnce(diagramId)
        } catch (firstError: IOException) {
            try {
                Thread.sleep(RETRY_DELAY_MS)
                fetchOnce(diagramId).also {
                    Log.i(TAG, "Repeated interactive chart fetch succeeded for $diagramId")
                }
            } catch (retryError: Throwable) {
                Log.e(TAG, "Failed to download interactive chart $diagramId", retryError)
                null
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to download interactive chart $diagramId", e)
            null
        }
    }

    @Throws(IOException::class)
    private fun fetchOnce(diagramId: DiagramEnum): String {
        val url = URL(diagramId.interactiveUrl)
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Unexpected HTTP status $responseCode for $diagramId")
            }

            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!isValidInteractiveHtml(html)) {
                throw IOException("Invalid interactive chart HTML for $diagramId")
            }
            return html
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TAG = "DiagramFetcher"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val RETRY_DELAY_MS = 1_500L

        internal fun isValidInteractiveHtml(html: String): Boolean {
            return html.isNotBlank() &&
                (html.contains("embed_chart", ignoreCase = true) || html.contains("<html", ignoreCase = true))
        }
    }
}
