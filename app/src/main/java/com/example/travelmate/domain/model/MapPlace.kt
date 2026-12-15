package com.example.travelmate.domain.model

data class GeoPoint(val latitude: Double, val longitude: Double) {
    init {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0) {
            "Tọa độ không hợp lệ."
        }
    }
    fun asQuery(): String = "$latitude,$longitude"
}

data class TravelEstimate(val meters: Double, val seconds: Double)
data class MapRoute(val encodedPolyline: String, val estimate: TravelEstimate)
data class OptimizedRoute(val route: MapRoute, val originalIndices: List<Int>)

enum class PlaceProvider { GOONG, GEOAPIFY, LOCAL }
val Destination.placeProvider: PlaceProvider
    get() = when {
        id.startsWith("goong_") -> PlaceProvider.GOONG
        id.startsWith("geoapify_") -> PlaceProvider.GEOAPIFY
        else -> PlaceProvider.LOCAL
    }
