package com.example.travelmate.data.remote

import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface NuiteeGatewayApi {
    @POST("nuitee-gateway")
    suspend fun invoke(
        @Header("apikey") publishableKey: String,
        @Body request: JsonObject
    ): Response<JsonObject>
}
