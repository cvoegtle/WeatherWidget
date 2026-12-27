package org.voegtle.weatherwidget.watch

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.voegtle.weatherwidget.data.WeatherData
import org.voegtle.weatherwidget.location.LocationDataSetFactory
import org.voegtle.weatherwidget.location.LocationIdentifier
import org.voegtle.weatherwidget.location.LocationSorter
import org.voegtle.weatherwidget.preferences.ApplicationPreferences
import org.voegtle.weatherwidget.util.MyGson
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.content.edit

const val WEATHER_DATA_PATH = WatchProtocol.WEATHER_DATA_PATH

class WatchDataPusher(val context: Context, val configuration: ApplicationPreferences) {
    private val locationDataSetFactory = LocationDataSetFactory(context)

    suspend fun sendWeatherData(
        weatherMap: HashMap<LocationIdentifier, WeatherData>,
        forcePush: Boolean = false,
        urgent: Boolean = false
    ): Boolean {
        val shouldPush = if (forcePush || isWatchKnown(context)) {
            true
        } else {
            val nodes = Wearable.getNodeClient(context).connectedNodes.awaitOrNull(NODE_TIMEOUT_MS)
            if (!nodes.isNullOrEmpty()) {
                markWatchKnown(context)
                true
            } else {
                false
            }
        }
        return if (shouldPush) pushWeatherData(weatherMap, urgent = urgent) else false
    }

    private suspend fun pushWeatherData(
        weatherMap: HashMap<LocationIdentifier, WeatherData>,
        urgent: Boolean
    ): Boolean {
        return try {
            val putDataRequest = buildPutDataRequest(weatherMap, urgent = urgent)
            val result = Wearable.getDataClient(context).putDataItem(putDataRequest)
                .awaitOrNull(PUSH_TIMEOUT_MS)
            if (result != null) {
                Log.d(TAG, "Sent weather data to Wear OS (urgent=$urgent)")
                true
            } else {
                Log.w(TAG, "Timed out or failed sending weather data to Wear OS")
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send weather data to Wear OS", e)
            false
        }
    }

    private fun buildPutDataRequest(
        weatherMap: HashMap<LocationIdentifier, WeatherData>,
        urgent: Boolean
    ): PutDataRequest {
        val locationDataSets = locationDataSetFactory.assembleLocationDataSets(configuration.locations, weatherMap)
        LocationSorter(context).sort(locationDataSets)

        val putDataRequest = PutDataRequest.create(WEATHER_DATA_PATH)
        val locationDataJson = MyGson().toJson(locationDataSets)
        putDataRequest.data = locationDataJson.toByteArray(Charsets.UTF_8)
        if (urgent) {
            putDataRequest.setUrgent()
        }
        return putDataRequest
    }

    private suspend fun <T> Task<T>.awaitOrNull(timeoutMs: Long): T? {
        return withTimeoutOrNull(timeoutMs.milliseconds) {
            suspendCancellableCoroutine { continuation ->
                addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
                addOnFailureListener { e ->
                    Log.w(TAG, "Play Services task failed", e)
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
                addOnCanceledListener {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            }
        }
    }

    companion object {
        const val KEY_URGENT_WATCH_PUSH = "urgent_watch_push"
        private const val TAG = "WatchDataPusher"
        private const val PREFS_NAME = "watch_pusher_prefs"
        private const val KEY_WATCH_KNOWN = "watch_known"
        private const val NODE_TIMEOUT_MS = 5_000L
        private const val PUSH_TIMEOUT_MS = 10_000L

        fun markWatchKnown(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit {
                    putBoolean(KEY_WATCH_KNOWN, true)
                }
        }

        fun isWatchKnown(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_WATCH_KNOWN, false)
        }
    }
}
