package org.voegtle.weatherwidget.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class UserLocationUpdater(context: Context) {
  private val appContext = context.applicationContext
  private val locationOrderStore: LocationOrderStore = LocationOrderStore(appContext)
  private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(appContext)

  fun hasForegroundLocationPermission(): Boolean {
    return ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
  }

  suspend fun updateLocationAndAwait(timeoutMs: Long = 10_000L): Boolean {
    if (!hasForegroundLocationPermission()) {
      return false
    }
    val location = fetchCurrentLocation(timeoutMs) ?: fetchLastLocation(3_000L)
    return if (location != null) {
      val userPosition = Position(
        latitude = location.latitude.toFloat(),
        longitude = location.longitude.toFloat()
      )
      locationOrderStore.writePosition(userPosition)
      true
    } else {
      false
    }
  }

  @SuppressLint("MissingPermission")
  private suspend fun fetchCurrentLocation(timeoutMs: Long): Location? {
    return withTimeoutOrNull(timeoutMs) {
      suspendCancellableCoroutine { continuation ->
        val cancellationTokenSource = CancellationTokenSource()
        continuation.invokeOnCancellation { cancellationTokenSource.cancel() }

        try {
          fusedLocationClient
            .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cancellationTokenSource.token)
            .addOnSuccessListener { location ->
              if (continuation.isActive) {
                continuation.resume(location)
              }
            }
            .addOnFailureListener { e ->
              Log.w(TAG, "Failed to fetch current location", e)
              if (continuation.isActive) {
                continuation.resume(null)
              }
            }
            .addOnCanceledListener {
              if (continuation.isActive) {
                continuation.resume(null)
              }
            }
        } catch (e: SecurityException) {
          Log.w(TAG, "Missing permission while fetching current location", e)
          if (continuation.isActive) {
            continuation.resume(null)
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Unexpected error while fetching current location", e)
          if (continuation.isActive) {
            continuation.resume(null)
          }
        }
      }
    }
  }

  @SuppressLint("MissingPermission")
  private suspend fun fetchLastLocation(timeoutMs: Long): Location? {
    return withTimeoutOrNull(timeoutMs) {
      suspendCancellableCoroutine { continuation ->
        try {
          fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
              if (continuation.isActive) {
                continuation.resume(location)
              }
            }
            .addOnFailureListener { e ->
              Log.w(TAG, "Failed to fetch last known location", e)
              if (continuation.isActive) {
                continuation.resume(null)
              }
            }
            .addOnCanceledListener {
              if (continuation.isActive) {
                continuation.resume(null)
              }
            }
        } catch (e: SecurityException) {
          Log.w(TAG, "Missing permission while fetching last known location", e)
          if (continuation.isActive) {
            continuation.resume(null)
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Unexpected error while fetching last known location", e)
          if (continuation.isActive) {
            continuation.resume(null)
          }
        }
      }
    }
  }

  companion object {
    private const val TAG = "UserLocationUpdater"
  }
}
