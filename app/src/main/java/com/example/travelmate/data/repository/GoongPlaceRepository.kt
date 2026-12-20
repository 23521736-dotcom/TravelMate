package com.example.travelmate.data.repository

import com.example.travelmate.data.remote.goong.*
import com.example.travelmate.domain.model.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject

@Singleton
class GoongPlaceRepository @Inject constructor(
    private val api: GoongApiService,
    private val config: GoongConfig,
    private val store: GoongRequestStore
) : com.example.travelmate.domain.repository.MapPlaceRepository {
    override val available: Boolean get() = config.restAvailable
    private suspend fun request(action: String, params: Map<String, String>, ttl: Long = 600_000L,
        block: suspend () -> JsonObject): JsonObject {
        check(available) { "Chưa cấu hình hoặc chưa bật Goong REST API." }
        val key = action + params.toSortedMap().entries.joinToString { "${it.key.length}:${it.key}${it.value.length}:${it.value}" }
        return store.get(key, ttl, validate = { body ->
            when (action) {
                "detail" -> (body.obj("result") ?: error("Địa điểm trả về không đầy đủ.")).asGoongDestination()
                "autocomplete" -> require(body["predictions"] is kotlinx.serialization.json.JsonArray || body.text("status") == "ZERO_RESULTS") { "Dịch vụ trả về danh sách địa điểm không hợp lệ." }
                "forward", "reverse", "locate" -> {
                    require(body["results"] is kotlinx.serialization.json.JsonArray || body.text("status") == "ZERO_RESULTS") { "Dịch vụ trả về địa chỉ không hợp lệ." }
                    body.items("results").forEach { it.asGoongDestination() }
                }
            }
        }, load = block)
    }
    override suspend fun autocomplete(query: String): List<Destination> {
        val input = query.trim().replace(Regex("\\s+"), " ")
        if (input.length < 3) return emptyList()
        require(input.length <= 200) { "Từ khóa quá dài." }
        val params = mapOf("input" to input, "limit" to "5")
        return request("autocomplete", params) { api.autocomplete(params) }.items("predictions").mapNotNull { it.asPrediction() }
    }
    override suspend fun detail(id: String): Destination {
        require(id.startsWith("goong_") && id.length > 6) { "ID địa điểm Goong không hợp lệ." }
        val rawId = id.removePrefix("goong_")
        val params = mapOf("place_id" to rawId)
        return (request("detail", params, 1_800_000) { api.detail(params) }.obj("result")
            ?: error("Goong trả về chi tiết rỗng.")).asGoongDestination(rawId)
    }
    override suspend fun forward(address: String): List<Destination> {
        require(address.trim().length in 3..300) { "Địa chỉ phải có từ 3 đến 300 ký tự." }
        val params = mapOf("address" to address.trim())
        return request("forward", params) { api.geocode(params) }.items("results").map { it.asGoongDestination() }
    }
    override suspend fun locate(id: String): Destination {
        require(id.startsWith("goong_") && id.length > 6) { "ID địa điểm Goong không hợp lệ." }
        val params = mapOf("place_id" to id.removePrefix("goong_"))
        val result = request("locate", params) { api.geocode(params) }.items("results").firstOrNull()
            ?: error("Không xác định được vị trí địa điểm.")
        return result.asGoongDestination().copy(id = id)
    }
    override suspend fun reverse(point: GeoPoint): List<Destination> {
        val params = mapOf("latlng" to point.asQuery())
        return request("reverse", params) { api.geocode(params) }.items("results").map { it.asGoongDestination() }
    }

    override suspend fun searchInArea(query: String, area: PlaceSearchArea, origin: GeoPoint): List<PlaceSuggestion> {
        val input = query.trim()
        if (input.length < 3) return emptyList()
        require(input.length <= 200)
        // Province filtering is independent of the circular location bias.
        val params = mapOf("input" to "$input ${area.province}", "location" to area.center.asQuery(),
            "origin" to origin.asQuery(), "radius" to "200", "limit" to "10", "more_compound" to "true")
        return request("autocomplete", params) { api.autocomplete(params) }.items("predictions")
            .mapNotNull { it.asAreaSuggestion(area.province) }.distinctBy { it.id }
    }
}
