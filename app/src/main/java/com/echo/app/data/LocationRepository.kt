package com.echo.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.util.Log
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.*

sealed class LocationState {
    object Loading : LocationState()
    data class Available(val location: EchoLocation) : LocationState()
    object PermissionDenied : LocationState()
    object LocationDisabled : LocationState()
    object Unavailable : LocationState()
    data class Error(val message: String) : LocationState()
}

data class EchoLocation(
    val latitude: Double,
    val longitude: Double,
    val name: String? = null
)

class LocationRepository(private val context: Context) {
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val userProfileRepository = UserProfileRepository()
    
    private val _currentLocationState = MutableStateFlow<LocationState>(LocationState.Loading)
    val currentLocationState: StateFlow<LocationState> = _currentLocationState.asStateFlow()

    private fun isLocationEnabled(): Boolean {
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
               locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation() {
        _currentLocationState.value = LocationState.Loading
        
        Log.d("LocationRepo", "Starting location fetch...")
        
        if (!isLocationEnabled()) {
            Log.w("LocationRepo", "Location services are disabled")
            _currentLocationState.value = LocationState.LocationDisabled
            return
        }

        try {
            // 1. Try to get a high accuracy location first (15s timeout)
            Log.d("LocationRepo", "Requesting fresh HIGH_ACCURACY location...")
            var location: Location? = withTimeoutOrNull(15000) {
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    CancellationTokenSource().token
                ).await()
            }

            // 2. If High Accuracy fails, try Balanced Power (10s timeout)
            if (location == null) {
                Log.w("LocationRepo", "Fresh HIGH_ACCURACY timed out. Trying BALANCED_POWER...")
                location = withTimeoutOrNull(10000) {
                    fusedLocationClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        CancellationTokenSource().token
                    ).await()
                }
            }

            // 3. Fallback to Last Known Location if fresh requests failed
            if (location == null) {
                Log.w("LocationRepo", "Fresh requests failed. Falling back to LastKnownLocation...")
                location = fusedLocationClient.lastLocation.await()
                if (location != null) Log.d("LocationRepo", "Found LastKnownLocation fallback")
            }

            if (location != null) {
                Log.d("LocationRepo", "Location obtained from ${if (location.provider != null) location.provider else "Fused"}")
                val coordsOnly = EchoLocation(location.latitude, location.longitude, null)
                _currentLocationState.value = LocationState.Available(coordsOnly)
                
                // Sync location with server
                userProfileRepository.updateLocation(location.latitude, location.longitude)
                
                // Try Geocoding in background (5s timeout)
                Log.d("LocationRepo", "Attempting geocoding...")
                val name = withTimeoutOrNull(5000) {
                    getPlaceName(location.latitude, location.longitude)
                }
                
                if (name != null) {
                    Log.d("LocationRepo", "Geocoding success: $name")
                    _currentLocationState.value = LocationState.Available(coordsOnly.copy(name = name))
                } else {
                    Log.w("LocationRepo", "Geocoding failed or timed out")
                }
            } else {
                Log.e("LocationRepo", "All location sources exhausted. Location unavailable.")
                _currentLocationState.value = LocationState.Unavailable
            }
        } catch (e: SecurityException) {
            Log.e("LocationRepo", "Permission missing during fetch", e)
            _currentLocationState.value = LocationState.PermissionDenied
        } catch (e: CancellationException) {
            // Re-throw CancellationException to allow proper coroutine cancellation handling
            throw e
        } catch (e: Exception) {
            Log.e("LocationRepo", "Unexpected error during fetch: ${e.message}", e)
            _currentLocationState.value = LocationState.Error(e.message ?: "Unknown error")
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): EchoLocation? {
        if (!isLocationEnabled()) return null

        return try {
            // High Accuracy Fresh
            var location: Location? = withTimeoutOrNull(10000) {
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    CancellationTokenSource().token
                ).await()
            }

            // Fallback to Last Known
            if (location == null) {
                location = fusedLocationClient.lastLocation.await()
            }

            location?.let {
                val name = withTimeoutOrNull(5000) {
                    getPlaceName(it.latitude, it.longitude)
                }
                EchoLocation(it.latitude, it.longitude, name)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun getPlaceName(lat: Double, lng: Double): String? {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lng, 1)
            if (addresses?.isNotEmpty() == true) {
                val address = addresses[0]
                val city = address.locality ?: address.subAdminArea ?: address.adminArea
                val country = address.countryName
                if (city != null) "$city, $country" else country
            } else null
        } catch (e: Exception) {
            null
        }
    }
}
