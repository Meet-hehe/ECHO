package com.echo.app.utils

import android.location.Location
import java.util.*

object LocationUtils {
    /**
     * Calculates distance between two points in meters.
     */
    fun calculateDistance(startLat: Double, startLng: Double, endLat: Double, endLng: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(startLat, startLng, endLat, endLng, results)
        return results[0]
    }

    /**
     * Formats distance into a human-readable string.
     */
    fun formatDistance(meters: Float): String {
        return when {
            meters < 1000 -> "${meters.toInt()} m"
            else -> {
                val km = meters / 1000f
                String.format(Locale.US, "%.1f km", km)
            }
        }
    }
}
