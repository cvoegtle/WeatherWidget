package org.voegtle.wetterwolkewatch.io

import android.content.Context
import android.util.Log
import com.google.gson.reflect.TypeToken
import org.voegtle.weatherwidget.data.LocationDataSet
import org.voegtle.weatherwidget.util.MyGson
import java.io.File

const val WEATHER_DATA_FILE = "location-data.json"

class WatchDataStore(val context: Context) {
    private val gson = MyGson()
    private val TAG = this::class.simpleName
    private val syncPrefs by lazy {
        context.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun readLocationDataSets(): List<LocationDataSet> {
        val file = File(context.filesDir, WEATHER_DATA_FILE)
        return if (file.exists()) {
            try {
                val json = file.readText()
                val listType = object : TypeToken<List<LocationDataSet>>() {}.type
                gson.fromJson(json, listType) ?: emptyList()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to deserialize weather data", e)
                emptyList()
            }
        } else {
            emptyList()
        }
    }

    fun writeLocationDataSets(jsonByteArray: ByteArray) {
        val json = jsonByteArray.toString(Charsets.UTF_8)
        val file = File(context.filesDir, WEATHER_DATA_FILE)
        val tempFile = File(context.filesDir, "$WEATHER_DATA_FILE.tmp")
        try {
            tempFile.writeText(json)
            if (!tempFile.renameTo(file)) {
                file.writeText(json)
                tempFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Atomic write failed, falling back to direct write", e)
            tempFile.delete()
            file.writeText(json)
        }
        syncPrefs.edit().putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis()).apply()
    }

    fun readLastSyncTimestampMillis(): Long {
        val stored = syncPrefs.getLong(KEY_LAST_SYNC_MS, 0L)
        if (stored > 0L) {
            return stored
        }
        val file = File(context.filesDir, WEATHER_DATA_FILE)
        return if (file.exists()) file.lastModified() else 0L
    }

    fun readLastRefreshRequestMillis(): Long {
        return syncPrefs.getLong(KEY_LAST_REFRESH_REQUEST_MS, 0L)
    }

    fun markRefreshRequested(nowMillis: Long = System.currentTimeMillis()) {
        syncPrefs.edit().putLong(KEY_LAST_REFRESH_REQUEST_MS, nowMillis).apply()
    }

    fun shouldRequestRefresh(
        hasData: Boolean,
        maxDataAgeMs: Long = DEFAULT_MAX_DATA_AGE_MS,
        minRequestIntervalMs: Long = DEFAULT_MIN_REQUEST_INTERVAL_MS,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return shouldRequestRefresh(
            hasData = hasData,
            lastSyncTimestampMillis = readLastSyncTimestampMillis(),
            lastRefreshRequestMillis = readLastRefreshRequestMillis(),
            nowMillis = nowMillis,
            maxDataAgeMs = maxDataAgeMs,
            minRequestIntervalMs = minRequestIntervalMs
        )
    }

    companion object {
        private const val SYNC_PREFS_NAME = "watch_sync_prefs"
        private const val KEY_LAST_SYNC_MS = "last_sync_timestamp_ms"
        private const val KEY_LAST_REFRESH_REQUEST_MS = "last_refresh_request_ms"
        const val DEFAULT_MAX_DATA_AGE_MS = 15 * 60 * 1000L
        const val DEFAULT_MIN_REQUEST_INTERVAL_MS = 3 * 60 * 1000L

        fun shouldRequestRefresh(
            hasData: Boolean,
            lastSyncTimestampMillis: Long,
            lastRefreshRequestMillis: Long,
            nowMillis: Long,
            maxDataAgeMs: Long = DEFAULT_MAX_DATA_AGE_MS,
            minRequestIntervalMs: Long = DEFAULT_MIN_REQUEST_INTERVAL_MS
        ): Boolean {
            val cooldownActive = lastRefreshRequestMillis in 1..nowMillis &&
                (nowMillis - lastRefreshRequestMillis) < minRequestIntervalMs
            if (cooldownActive) {
                return false
            }
            if (!hasData) {
                return true
            }
            val dataFresh = lastSyncTimestampMillis in 1..nowMillis &&
                (nowMillis - lastSyncTimestampMillis) < maxDataAgeMs
            return !dataFresh
        }
    }
}
