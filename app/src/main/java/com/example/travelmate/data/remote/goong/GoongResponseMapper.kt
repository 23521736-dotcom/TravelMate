package com.example.travelmate.data.remote.goong

import com.example.travelmate.domain.model.*
import kotlinx.serialization.json.*

internal fun JsonObject.text(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject
internal fun JsonObject.items(key: String): List<JsonObject> = (get(key) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
internal fun JsonObject.number(key: String): Double? = (get(key) as? JsonPrimitive)?.doubleOrNull

internal fun JsonObject.checkGoongStatus(): JsonObject {
    val status = text("status").ifBlank { text("code") }
    when (status.uppercase()) {
        "", "OK", "ZERO_RESULTS" -> Unit
        "OVER_QUERY_LIMIT", "RESOURCE_EXHAUSTED" -> throw MapServiceException(MapFailureReason.QUOTA)
        "REQUEST_DENIED", "UNAUTHENTICATED" -> throw MapServiceException(MapFailureReason.ACCESS_DENIED)
        else -> error("Goong không xử lý được yêu cầu ($status).")
    }
    return this
}

internal fun JsonObject.asPrediction(): Destination? {
    val rawId = text("place_id").takeIf(String::isNotBlank) ?: return null
    val title = obj("structured_formatting")?.text("main_text").orEmpty().ifBlank { text("description") }
    return Destination(id = "goong_$rawId", name = title, location = text("description"), country = "VN")
}

internal fun JsonObject.asAreaSuggestion(requiredProvince: String): PlaceSuggestion? {
    val province = obj("compound")?.text("province").orEmpty()
    val id = text("place_id")
    if (!sameProvince(province, requiredProvince) || id.isBlank()) return null
    return PlaceSuggestion("goong_$id", obj("structured_formatting")?.text("main_text").orEmpty().ifBlank { text("description") },
        text("description"), province, number("distance_meters")?.takeIf { it.isFinite() && it >= 0 })
}

internal fun JsonObject.asGoongDestination(fallbackId: String? = null): Destination {
    val rawId = text("place_id").ifBlank { fallbackId.orEmpty() }
    require(rawId.isNotBlank()) { "Goong trả về địa điểm thiếu ID." }
    val location = obj("geometry")?.obj("location") ?: error("Địa điểm chưa có tọa độ.")
    val lat = location.number("lat") ?: error("Địa điểm thiếu vĩ độ.")
    val lng = location.number("lng") ?: error("Địa điểm thiếu kinh độ.")
    GeoPoint(lat, lng)
    val address = text("formatted_address")
    return Destination(id = "goong_$rawId", name = text("name").ifBlank { address.substringBefore(',') },
        location = address, country = "VN", latitude = lat, longitude = lng,
        province = obj("compound")?.text("province").orEmpty())
}

internal fun JsonObject.asDirection(): MapRoute {
    val route = items("routes").firstOrNull() ?: error("Không tìm thấy tuyến đường phù hợp.")
    val legs = route.items("legs")
    require(legs.isNotEmpty()) { "Tuyến đường không có chặng di chuyển." }
    fun sum(field: String) = legs.sumOf { it.obj(field)?.number("value") ?: error("Tuyến đường thiếu $field.") }
    return MapRoute(route.obj("overview_polyline")?.text("points").orEmpty(), TravelEstimate(sum("distance"), sum("duration")))
}

internal fun JsonObject.asOptimizedRoute(size: Int): OptimizedRoute {
    val trip = items("trips").singleOrNull() ?: error("Goong không trả về một hành trình duy nhất.")
    val waypoints = items("waypoints")
    require(waypoints.size == size) { "Hành trình tối ưu trả thiếu điểm." }
    val indexed = waypoints.mapIndexed { index, waypoint ->
        val order = waypoint.number("waypoint_index") ?: error("Thiếu thứ tự điểm tối ưu.")
        require(order == order.toInt().toDouble()) { "Thứ tự điểm không hợp lệ." }
        index to order.toInt()
    }
    require(indexed.map { it.second }.sorted() == (0 until size).toList()) { "Thứ tự tối ưu bị trùng hoặc thiếu." }
    return OptimizedRoute(MapRoute(trip.text("geometry"), TravelEstimate(
        trip.number("distance") ?: error("Thiếu khoảng cách hành trình."),
        trip.number("duration") ?: error("Thiếu thời gian hành trình.")
    )), indexed.sortedBy { it.second }.map { it.first })
}
