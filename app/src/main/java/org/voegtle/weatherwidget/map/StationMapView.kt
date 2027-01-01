package org.voegtle.weatherwidget.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import org.voegtle.weatherwidget.R
import org.voegtle.weatherwidget.location.LocationIdentifier
import org.voegtle.weatherwidget.location.Position

private val GERMAN_STATIONS = setOf(
    LocationIdentifier.Paderborn,
    LocationIdentifier.BadLippspringe,
    LocationIdentifier.Leopoldshoehe,
    LocationIdentifier.Bonn,
    LocationIdentifier.Magdeburg,
    LocationIdentifier.Herzogenaurach,
    LocationIdentifier.Freiburg,
    LocationIdentifier.Grossenbrode
)

/** Rough center of Germany, used as fallback when no station coordinates are available. */
private val GERMANY_CENTER = LatLng(51.0, 9.8)
private const val GERMANY_ZOOM = 5.5f

private const val BBOX_MARGIN = 0.1

private const val USER_LOCATION_MARKER_KEY = "user_location"
private const val USER_LOCATION_ICON_DP = 20f

@Composable
fun StationMapView(
    pins: List<StationPin>,
    userPosition: Position,
    modifier: Modifier = Modifier,
    onPinClick: (StationPin) -> Unit
) {
    val density = LocalDensity.current
    val boundsPaddingPx = with(density) { 24.dp.toPx() }.toInt()

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition(GERMANY_CENTER, GERMANY_ZOOM, 0f, 0f)
    }

    GoogleMap(
        modifier = modifier,
        cameraPositionState = cameraPositionState,
        properties = MapProperties(mapType = MapType.NORMAL),
        uiSettings = MapUiSettings(zoomControlsEnabled = true),
        onMapLoaded = {
            boundingBoxOfGermanStations(pins)?.let { bounds ->
                cameraPositionState.move(CameraUpdateFactory.newLatLngBounds(bounds, boundsPaddingPx))
            }
        }
    ) {
        pins.forEach { pin ->
            Marker(
                state = rememberMarkerState(
                    key = pin.locationIdentifier.name,
                    position = LatLng(pin.position.latitude.toDouble(), pin.position.longitude.toDouble())
                ),
                title = pin.name,
                onClick = {
                    onPinClick(pin)
                    true
                }
            )
        }
        val userLocationIcon = rememberUserLocationIcon()
        Marker(
            state = rememberMarkerState(
                key = USER_LOCATION_MARKER_KEY,
                position = LatLng(userPosition.latitude.toDouble(), userPosition.longitude.toDouble())
            ),
            title = stringResource(R.string.user_location),
            icon = userLocationIcon,
            anchor = Offset(0.5f, 0.5f)
        )
    }
}

/** Blauer Punkt mit weissem Rand, wie "Mein Standort" in Google Maps. */
@Composable
private fun rememberUserLocationIcon(): BitmapDescriptor {
    val density = LocalDensity.current.density
    return remember(density) {
        val sizePx = (USER_LOCATION_ICON_DP * density).toInt()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.WHITE
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f - density, paint)
        paint.color = 0xFF4285F4.toInt()
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f - 3 * density, paint)
        BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}

private fun boundingBoxOfGermanStations(pins: List<StationPin>): LatLngBounds? {
    val germanPins = pins.filter { it.locationIdentifier in GERMAN_STATIONS }
    if (germanPins.isEmpty()) {
        return null
    }
    val latitudes = germanPins.map { it.position.latitude.toDouble() }
    val longitudes = germanPins.map { it.position.longitude.toDouble() }
    val marginLat = (latitudes.max() - latitudes.min()) * BBOX_MARGIN
    val marginLon = (longitudes.max() - longitudes.min()) * BBOX_MARGIN
    val southWest = LatLng(latitudes.min() - marginLat, longitudes.min() - marginLon)
    val northEast = LatLng(latitudes.max() + marginLat, longitudes.max() + marginLon)
    return LatLngBounds(southWest, northEast)
}