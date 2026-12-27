package org.voegtle.weatherwidget.widget

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.voegtle.weatherwidget.cache.WeatherDataCache
import org.voegtle.weatherwidget.data.LocationDataSet
import org.voegtle.weatherwidget.location.LocationDataSetFactory
import org.voegtle.weatherwidget.location.LocationOrderStore
import org.voegtle.weatherwidget.location.LocationSorter
import org.voegtle.weatherwidget.location.UserLocationUpdater
import org.voegtle.weatherwidget.notification.NotificationSystemManager
import org.voegtle.weatherwidget.preferences.ApplicationPreferences
import org.voegtle.weatherwidget.preferences.OrderCriteria
import org.voegtle.weatherwidget.preferences.WeatherPreferencesReader
import org.voegtle.weatherwidget.util.ContextUtil
import org.voegtle.weatherwidget.util.FetchAllResponse
import org.voegtle.weatherwidget.util.WeatherDataFetcher
import org.voegtle.weatherwidget.watch.WatchDataPusher

class WidgetUpdateWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    private val configuration: ApplicationPreferences
    private val weatherDataFetcher = WeatherDataFetcher(ContextUtil.getBuildNumber(appContext))
    private val locationDataSetFactory = LocationDataSetFactory(applicationContext)
    private val locationOrderStore = LocationOrderStore(applicationContext)
    private val locationSorter = LocationSorter(applicationContext)
    private val userLocationUpdater = UserLocationUpdater(applicationContext)
    private val weatherDataCache = WeatherDataCache(applicationContext)
    private val watchDataPusher: WatchDataPusher


    init {
        val weatherPreferencesReader = WeatherPreferencesReader(applicationContext)
        configuration = weatherPreferencesReader.read()
        watchDataPusher = WatchDataPusher(applicationContext, configuration)
    }

    override suspend fun doWork(): Result {
        try {
            val response = coroutineScope {
                val locationUpdateJob = if (locationOrderStore.readOrderCriteria() == OrderCriteria.location) {
                    async { userLocationUpdater.updateLocationAndAwait() }
                } else {
                    null
                }
                val weatherResponse = withContext(Dispatchers.IO) { fetchWeatherDataFromServer() }
                locationUpdateJob?.await()
                weatherResponse
            }
            if (response.valid) {
                updatedCache(response)
                updateWatch(response)

                val locationDataSets = convertToSortedLocationDataSets(response)
                updateWeatherWidgetState(applicationContext, locationDataSets)
                updateNotification(response)
            } else {
                Log.e(WidgetUpdateWorker::class.java.toString(), "Failed to fetch weather data in background")
                if (runAttemptCount < 1) {
                    Log.w(WidgetUpdateWorker::class.java.toString(), "Retrying weather data fetch once")
                    return Result.retry()
                }
            }
        } catch (th: Throwable) {
            Log.e(WidgetUpdateWorker::class.java.toString(), "Failed to update widget in background", th)
            return Result.failure()
        }

        return Result.success()
    }

    private fun updatedCache(response: FetchAllResponse) {
        weatherDataCache.write(response)
    }

    private suspend fun updateWatch(response: FetchAllResponse) {
        if (response.valid) {
            val urgent = inputData.getBoolean(WatchDataPusher.KEY_URGENT_WATCH_PUSH, false)
            watchDataPusher.sendWeatherData(response.weatherMap, urgent = urgent)
        }
    }

    private fun convertToSortedLocationDataSets(response: FetchAllResponse): List<LocationDataSet> {
        val locationDataSets = locationDataSetFactory.assembleLocationDataSets(configuration.locations, response.weatherMap)
        locationSorter.sort(locationDataSets)
        return locationDataSets
    }

    private fun fetchWeatherDataFromServer(): FetchAllResponse {
        if (configuration.locations.isEmpty()) {
            return FetchAllResponse(true, HashMap())
        }
        return weatherDataFetcher.fetchAllWeatherDataFromServer(configuration.locations, configuration.secret!!)
    }

    private fun updateNotification(data: FetchAllResponse) {
        val notificationManager = NotificationSystemManager(applicationContext, configuration)
        notificationManager.updateNotification(data)
    }
}
