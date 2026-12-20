package com.example.travelmate.data.remote

import com.example.travelmate.BuildConfig
import com.example.travelmate.domain.model.HotelRateSearch
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import retrofit2.Retrofit

/** Routes provider requests through Supabase so Android does not call LiteAPI directly. */
@Singleton
class NuiteeEdgeClient @Inject constructor(
    @Named("NuiteeGatewayRetrofit") retrofit: Retrofit
) {
    private val api = retrofit.create(NuiteeGatewayApi::class.java)
    private val supabaseKey = BuildConfig.SUPABASE_KEY

    suspend fun searchHotels(
        latitude: Double,
        longitude: Double,
        radiusKm: Int,
        limit: Int = 20,
        offset: Int = 0
    ): Map<String, Any?> = call("searchHotels") {
        put("latitude", latitude)
        put("longitude", longitude)
        put("radiusKm", radiusKm)
        put("limit", limit)
        put("offset", offset)
    }

    suspend fun searchHotelsByCity(city: String, countryCode: String, limit: Int = 20, offset: Int = 0): Map<String, Any?> =
        call("searchHotels") {
            put("city", city.trim())
            put("countryCode", countryCode.uppercase())
            put("limit", limit)
            put("offset", offset)
        }

    suspend fun hotelDetail(hotelId: String): Map<String, Any?> = call("getHotelDetail") {
        put("hotelId", hotelId)
    }

    suspend fun hotelReviews(hotelId: String, language: String = "vi"): Map<String, Any?> = call("getHotelReviews") {
        put("hotelId", hotelId)
        put("language", language)
    }

    suspend fun hotelRates(request: HotelRateSearch): Map<String, Any?> = call("searchHotelRates") {
        putJsonArray("hotelIds") { request.hotelIds.forEach { add(JsonPrimitive(it)) } }
        put("checkin", request.checkIn)
        put("checkout", request.checkOut)
        put("currency", request.currency)
        put("guestNationality", request.guestNationality.uppercase())
        putJsonArray("occupancies") {
            request.occupancies.forEach { occupancy ->
                add(buildJsonObject {
                    put("adults", occupancy.adults)
                    putJsonArray("childrenAges") { occupancy.childrenAges.forEach { add(JsonPrimitive(it)) } }
                })
            }
        }
        request.sessionId?.takeIf(String::isNotBlank)?.let { put("sessionId", it) }
    }

    private suspend fun call(action: String, buildParams: JsonObjectBuilder.() -> Unit): Map<String, Any?> {
        if (supabaseKey.isBlank()) throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.CONFIGURATION)
        val response = try { api.invoke(
            publishableKey = supabaseKey,
            request = buildJsonObject {
                put("action", action)
                put("params", buildJsonObject(buildParams))
            }
        ) } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: java.io.IOException) { throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.NETWORK, cause = error) }
        catch (error: kotlinx.serialization.SerializationException) { throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.INVALID_RESPONSE, cause = error) }
        val body = response.body()
        if (!response.isSuccessful) {
            val error = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(response.errorBody()?.string().orEmpty()) as? JsonObject }.getOrNull()
            val code = error?.messageAt("error", "code") ?: error?.messageAt("code")
            val reason = hotelFailureFor(response.code(), code)
            throw com.example.travelmate.domain.model.HotelServiceException(reason, error?.messageAt("error", "requestId"))
        }
        return body?.toAnyMap() ?: error("Nuitee gateway trả về dữ liệu rỗng.")
    }

    private fun JsonObject.messageAt(vararg path: String): String? {
        var current: JsonElement = this
        for (key in path) current = (current as? JsonObject)?.get(key) ?: return null
        return (current as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
    }

    private fun JsonObject.toAnyMap(): Map<String, Any?> = mapValues { (_, value) -> value.toAny() }

    private fun JsonElement.toAny(): Any? = when (this) {
        JsonNull -> null
        is JsonObject -> toAnyMap()
        is JsonArray -> map { element -> element.toAny() }
        is JsonPrimitive -> booleanOrNull ?: longOrNull ?: doubleOrNull ?: content
    }
}

internal fun hotelFailureFor(status: Int, code: String?): com.example.travelmate.domain.model.HotelFailure = when {
    code == "NOT_FOUND" || code == "CONFIGURATION" -> com.example.travelmate.domain.model.HotelFailure.CONFIGURATION
    status == 401 || status == 403 || code == "UPSTREAM_AUTH" -> com.example.travelmate.domain.model.HotelFailure.AUTHORIZATION
    status == 429 || code == "RATE_LIMIT" -> com.example.travelmate.domain.model.HotelFailure.LIMIT
    code == "INVALID_RESPONSE" -> com.example.travelmate.domain.model.HotelFailure.INVALID_RESPONSE
    else -> com.example.travelmate.domain.model.HotelFailure.PROVIDER
}
