package com.echo.app.data

import org.osmdroid.util.GeoPoint

class MapStateRepository private constructor() {
    var cameraCenter: GeoPoint? = null
    var zoomLevel: Double = 15.0
    var selectedEchoId: String? = null
    var lastRadiusMeters: Float = 1000f

    companion object {
        @Volatile
        private var INSTANCE: MapStateRepository? = null

        fun getInstance(): MapStateRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MapStateRepository().also { INSTANCE = it }
            }
        }
    }
}
