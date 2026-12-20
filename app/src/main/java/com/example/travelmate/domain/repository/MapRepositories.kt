package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.*
import com.example.travelmate.util.NetworkResult
import kotlinx.coroutines.flow.Flow

interface PlaceSearchRepository {
    fun search(query: String): Flow<NetworkResult<List<Destination>>>
}

interface MapPlaceRepository {
    val available: Boolean
    suspend fun autocomplete(query: String): List<Destination>
    suspend fun detail(id: String): Destination
    suspend fun locate(id: String): Destination
    suspend fun forward(address: String): List<Destination>
    suspend fun reverse(point: GeoPoint): List<Destination>
    suspend fun searchInArea(query: String, area: PlaceSearchArea, origin: GeoPoint): List<PlaceSuggestion>
}

interface RoutingRepository {
    suspend fun staticRoute(origin: GeoPoint, destination: GeoPoint): ByteArray
    suspend fun optimize(points: List<GeoPoint>): OptimizedRoute
    suspend fun direction(origin: GeoPoint, destination: GeoPoint): MapRoute
    suspend fun matrix(origin: GeoPoint, destinations: List<GeoPoint>): List<TravelEstimate?>
}
