package com.echo.app.data

import com.echo.app.utils.LocationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class EchoWithDistance(
    val echo: Echo,
    val distanceMeters: Float,
    val distanceDisplay: String
)

class NearbyEchoRepository(private val echoRepository: EchoRepository) {

    fun getNearbyEchos(
        userLat: Double,
        userLng: Double,
        radiusMeters: Float
    ): Flow<List<EchoWithDistance>> {
        return echoRepository.echos.map { echos ->
            // Move calculations to Default dispatcher (optimized for CPU work)
            withContext(Dispatchers.Default) {
                echos.filter { it.latitude != null && it.longitude != null }
                    .map { echo ->
                        val distance = LocationUtils.calculateDistance(
                            userLat, userLng,
                            echo.latitude!!, echo.longitude!!
                        )
                        EchoWithDistance(
                            echo = echo,
                            distanceMeters = distance,
                            distanceDisplay = LocationUtils.formatDistance(distance)
                        )
                    }
                    .filter { it.distanceMeters <= radiusMeters }
                    .sortedBy { it.distanceMeters }
                    .take(100) // Optimization: Display maximum of 100 closest Echos
            }
        }
    }
}
