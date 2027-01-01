package org.voegtle.weatherwidget.map

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import org.voegtle.weatherwidget.R
import org.voegtle.weatherwidget.cache.WeatherDataCache
import org.voegtle.weatherwidget.location.LocationData
import org.voegtle.weatherwidget.location.LocationFactory
import org.voegtle.weatherwidget.location.LocationOrderStore
import org.voegtle.weatherwidget.preferences.WeatherPreferencesReader
import org.voegtle.weatherwidget.ui.theme.WeatherWidgetTheme

class StationMapActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val pins = readStationPins()
        val userPosition = LocationOrderStore(this).readPosition()
        val appTheme = WeatherPreferencesReader(applicationContext).read().appTheme

        setContent {
            var selectedPin by remember { mutableStateOf<StationPin?>(null) }
            WeatherWidgetTheme(appTheme = appTheme) {
                Scaffold(
                    topBar = { StationMapTopBar(onBackClick = { finish() }) }
                ) { padding ->
                    StationMapView(
                        pins = pins,
                        userPosition = userPosition,
                        modifier = Modifier.padding(padding).fillMaxSize(),
                        onPinClick = { selectedPin = it }
                    )
                    selectedPin?.let { pin ->
                        StationDataDialog(pin = pin, onDismiss = { selectedPin = null })
                    }
                }
            }
        }
    }

    private fun readStationPins(): List<StationPin> {
        val weatherMap = WeatherDataCache(this).read()?.weatherMap ?: return emptyList()
        return LocationFactory.buildWeatherLocations(resources).mapNotNull { location ->
            val weatherData = weatherMap[location.key] ?: return@mapNotNull null
            val position = weatherData.position
            if (position.latitude == 0.0F && position.longitude == 0.0F) {
                return@mapNotNull null
            }
            StationPin(
                locationIdentifier = location.key,
                name = location.name,
                shortName = location.shortName,
                position = position,
                weatherData = weatherData
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationMapTopBar(onBackClick: () -> Unit) {
    TopAppBar(
        title = { Text(stringResource(R.string.action_map)) },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }
    )
}

@Composable
private fun StationDataDialog(pin: StationPin, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pin.name,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = pin.weatherData.localtime,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        text = { LocationData(pin.weatherData, Color.Transparent) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.map_close))
            }
        }
    )
}