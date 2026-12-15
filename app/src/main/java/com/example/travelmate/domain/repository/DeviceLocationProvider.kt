package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.GeoPoint

interface DeviceLocationProvider {
    suspend fun current(): GeoPoint
}
