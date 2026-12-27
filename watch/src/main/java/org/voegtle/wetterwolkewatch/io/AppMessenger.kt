package org.voegtle.wetterwolkewatch.io

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.voegtle.weatherwidget.watch.WatchProtocol
import kotlin.time.Duration.Companion.milliseconds

class AppMessenger(private val context: Context) {
    private val TAG = this::class.java.simpleName

    suspend fun requestDataUpdate(includeStatistics: Boolean = false): Boolean {
        val payload = if (includeStatistics) {
            WatchProtocol.PAYLOAD_WITH_STATISTICS
        } else {
            WatchProtocol.PAYLOAD_WEATHER_ONLY
        }.toByteArray(Charsets.UTF_8)

        return try {
            withTimeoutOrNull(SEND_TIMEOUT_MS.milliseconds) {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                if (nodes.isEmpty()) {
                    Log.d(TAG, "No connected nodes found for refresh request")
                    return@withTimeoutOrNull false
                }
                var anySent = false
                for (node in nodes) {
                    try {
                        Wearable.getMessageClient(context).sendMessage(
                            node.id,
                            WatchProtocol.REFRESH_DATA_PATH,
                            payload
                        ).await()
                        Log.d(TAG, "Request sent to ${node.displayName} (includeStatistics=$includeStatistics)")
                        anySent = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to send request to ${node.displayName}", e)
                    }
                }
                anySent
            } ?: run {
                Log.w(TAG, "Timed out while sending refresh request")
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request data update", e)
            false
        }
    }

    companion object {
        private const val SEND_TIMEOUT_MS = 5_000L
    }
}
