package org.voegtle.wetterwolkewatch.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import org.voegtle.weatherwidget.data.LocationDataSet
import org.voegtle.weatherwidget.data.Statistics
import org.voegtle.weatherwidget.data.StatisticsSet
import org.voegtle.weatherwidget.data.WeatherData
import org.voegtle.weatherwidget.util.DataFormatter
import org.voegtle.wetterwolkewatch.R
import org.voegtle.wetterwolkewatch.io.AppMessenger
import org.voegtle.wetterwolkewatch.io.WatchDataStore
import org.voegtle.wetterwolkewatch.presentation.WeatherWatchActivity
import kotlin.math.max
import kotlin.math.min

class WeatherComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val previewIcon = MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_weather_sun)
        ).build()

        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = 22.5f,
                min = 15.0f,
                max = 28.0f,
                contentDescription = PlainComplicationText.Builder("22,5°C (Min 15°, Max 28°)").build()
            )
                .setText(PlainComplicationText.Builder("22,5°").build())
                .setMonochromaticImage(previewIcon)
                .build()

            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("22,5°").build(),
                contentDescription = PlainComplicationText.Builder("22,5°C").build()
            )
                .setMonochromaticImage(previewIcon)
                .build()

            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val dataStore = WatchDataStore(this)
        val locationDataSet = dataStore.readLocationDataSets().firstOrNull()
        if (dataStore.shouldRequestRefresh(hasData = locationDataSet != null)) {
            if (AppMessenger(this).requestDataUpdate(includeStatistics = false)) {
                dataStore.markRefreshRequested()
            }
        }
        return createComplicationData(request.complicationType, locationDataSet)
    }

    private fun createComplicationData(type: ComplicationType, locationDataSet: LocationDataSet?): ComplicationData {
        if (locationDataSet == null) {
            return when (type) {
                ComplicationType.RANGED_VALUE -> createRangedNoData()
                else -> createShortTextData("-", getString(R.string.waiting_for_data), null)
            }
        }

        val weatherData = locationDataSet.weatherData
        val todayStats = locationDataSet.statistics?.get(Statistics.TimeRange.today)
        val dataFormatter = DataFormatter()
        val formattedTemperatureShort: String = dataFormatter.formatTemperatureShort(weatherData.temperature)
        val formattedTemperature: String = dataFormatter.formatTemperature(weatherData.temperature)
        val weatherIcon = createWeatherIcon(weatherData)

        if (type == ComplicationType.RANGED_VALUE) {
            return createRangedValueComplication(
                todayStats,
                weatherData,
                formattedTemperature,
                formattedTemperatureShort,
                weatherIcon
            )
        } else {
            return createShortTextData(formattedTemperatureShort, formattedTemperature, weatherIcon)
        }
    }

    private fun createRangedValueComplication(
        todayStats: StatisticsSet?,
        weatherData: WeatherData,
        formattedTemperature: String,
        formattedTemperatureShort: String,
        weatherIcon: MonochromaticImage?
    ): RangedValueComplicationData {
        val dataFormatter = DataFormatter()

        val min = todayStats?.minTemperature ?: (weatherData.temperature - 5.0f)
        val max = todayStats?.maxTemperature ?: (weatherData.temperature + 5.0f)

        val effectiveMin = min(min, weatherData.temperature)
        val effectiveMax = max(max, weatherData.temperature)
        val safeMax = if (effectiveMin >= effectiveMax) effectiveMin + 1.0f else effectiveMax
        val safeValue = weatherData.temperature.coerceIn(effectiveMin, safeMax)

        val contentDescription = if (todayStats?.minTemperature != null && todayStats.maxTemperature != null) {
            "$formattedTemperature (Min ${dataFormatter.formatTemperature(effectiveMin)}, Max ${dataFormatter.formatTemperature(effectiveMax)})"
        } else {
            formattedTemperature
        }

        val builder = RangedValueComplicationData.Builder(
            value = safeValue,
            min = effectiveMin,
            max = safeMax,
            contentDescription = PlainComplicationText.Builder(contentDescription).build()
        )
            .setText(PlainComplicationText.Builder(formattedTemperatureShort).build())
            .setTapAction(buildTapAction())

        weatherIcon?.let {
            builder.setMonochromaticImage(it)
        }

        return builder.build()
    }

    private fun createWeatherIcon(weatherData: WeatherData?): MonochromaticImage {
        val isRaining = weatherData?.let {
            it.isRaining || (it.rain ?: 0f) > 0f
        } ?: false

        val isSunny = (weatherData?.solarradiation ?: 0f) > 500f

        val iconRes = when {
            weatherData == null -> R.drawable.ic_launcher_foreground
            isRaining -> R.drawable.ic_weather_rain
            isSunny -> R.drawable.ic_weather_sun
            else -> R.drawable.ic_launcher_foreground
        }
        val icon = Icon.createWithResource(this, iconRes)
        return MonochromaticImage.Builder(icon).build()
    }

    private fun createRangedNoData(): ComplicationData {
        val defaultIcon = MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_launcher_foreground)
        ).build()

        return RangedValueComplicationData.Builder(
            value = 0f,
            min = 0f,
            max = 100f,
            contentDescription = PlainComplicationText.Builder(getString(R.string.waiting_for_data)).build()
        )
            .setText(PlainComplicationText.Builder("-").build())
            .setMonochromaticImage(defaultIcon)
            .setTapAction(buildTapAction())
            .build()
    }

    private fun createShortTextData(
        text: String,
        contentDescription: String,
        weatherIcon: MonochromaticImage?
    ): ShortTextComplicationData {
        val builder = ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(text).build(),
            contentDescription = PlainComplicationText.Builder(contentDescription).build()
        )
            .setTapAction(buildTapAction())

        weatherIcon?.let {
            builder.setMonochromaticImage(it)
        }

        return builder.build()
    }

    private fun buildTapAction(): PendingIntent {
        val intent = Intent(this, WeatherWatchActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
