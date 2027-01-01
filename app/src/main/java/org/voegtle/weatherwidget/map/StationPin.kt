package org.voegtle.weatherwidget.map

import org.voegtle.weatherwidget.data.WeatherData
import org.voegtle.weatherwidget.location.LocationIdentifier
import org.voegtle.weatherwidget.location.Position

data class StationPin(
    val locationIdentifier: LocationIdentifier,
    val name: String,
    val shortName: String,
    val position: Position,
    val weatherData: WeatherData
)