package com.example.travelmate.data.remote.goong

import kotlinx.serialization.json.JsonObject
import retrofit2.http.GET
import retrofit2.http.QueryMap

interface GoongApiService {
    // Public docs currently use this versionless route endpoint; do not invent /v2/staticmap.
    @GET("staticmap/route") suspend fun staticRoute(@QueryMap params: Map<String, String>): okhttp3.ResponseBody
    @GET("v2/place/autocomplete") suspend fun autocomplete(@QueryMap params: Map<String, String>): JsonObject
    @GET("v2/place/detail") suspend fun detail(@QueryMap params: Map<String, String>): JsonObject
    @GET("v2/geocode") suspend fun geocode(@QueryMap params: Map<String, String>): JsonObject
    @GET("v2/direction") suspend fun direction(@QueryMap params: Map<String, String>): JsonObject
    @GET("v2/distancematrix") suspend fun matrix(@QueryMap params: Map<String, String>): JsonObject
    @GET("v2/trip") suspend fun trip(@QueryMap params: Map<String, String>): JsonObject
}
