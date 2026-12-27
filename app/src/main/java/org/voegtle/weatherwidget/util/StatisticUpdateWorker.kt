package org.voegtle.weatherwidget.util

import android.content.Context
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.voegtle.weatherwidget.data.Statistics
import org.voegtle.weatherwidget.cache.State
import org.voegtle.weatherwidget.cache.StateCache
import org.voegtle.weatherwidget.cache.WeatherDataCache
import org.voegtle.weatherwidget.location.LocationIdentifier
import org.voegtle.weatherwidget.watch.WatchDataPusher
import java.util.Date

class StatisticUpdateWorker(appContext: Context, workerParams: WorkerParameters) : UpdateWorker(appContext, workerParams) {
    companion object {
        const val STATISTIC_DATA = "STATISTIC_DATA"
    }
    private val stateCache = StateCache(appContext)
    val weatherDataCache = WeatherDataCache(appContext)
    val watchDataPusher: WatchDataPusher = WatchDataPusher(applicationContext, configuration)

    override suspend fun doWork(): Result {
        val updateCandidates = configuration.locations.map { it.key }.toList()
        val outdatedLocations = lookupOutdatedLocations(updateCandidates)

        if (outdatedLocations.isNotEmpty()) {
            val statistics = withContext(Dispatchers.IO) {
                weatherDataFetcher.fetchStatisticsFromUrl(outdatedLocations)
            }
            updateStateCache(statistics)
            updateWatch()
        }
        return Result.success()
    }

    private suspend fun updateWatch() {
        val weatherData = weatherDataCache.read()
        if (weatherData != null && weatherData.valid) {
            val urgent = inputData.getBoolean(WatchDataPusher.KEY_URGENT_WATCH_PUSH, false)
            watchDataPusher.sendWeatherData(weatherData.weatherMap, urgent = urgent)
        }
    }

    private fun lookupOutdatedLocations(updateCandidates: Collection<LocationIdentifier>): ArrayList<LocationIdentifier> {
        val outdatedLocations = ArrayList<LocationIdentifier>()
        for (locationIdentifier in updateCandidates) {
            val state = stateCache.read(locationIdentifier)
            if (state.outdated() && state.isExpanded) {
                outdatedLocations.add(locationIdentifier)
            }

        }
        return outdatedLocations
    }

    private fun updateStateCache(statistics: Collection<Statistics>) {
        for (statistic in statistics) {
            val state = State(statistic.id, true, Date(), MyGson().toJson(statistic))
            stateCache.save(state)
        }
    }

}
