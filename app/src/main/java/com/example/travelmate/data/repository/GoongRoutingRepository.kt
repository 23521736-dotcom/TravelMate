package com.example.travelmate.data.repository

import com.example.travelmate.data.remote.goong.*
import com.example.travelmate.domain.model.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject

@Singleton
class GoongRoutingRepository @Inject constructor(
    private val api: GoongApiService,
    private val config: GoongConfig,
    private val store: GoongRequestStore
) : com.example.travelmate.domain.repository.RoutingRepository {
    private fun requireConfigured() = check(config.restAvailable) { "Chưa cấu hình Goong để tính đường đi." }
    override suspend fun staticRoute(origin: GeoPoint, destination: GeoPoint): ByteArray {
        requireConfigured()
        val params = mapOf("origin" to origin.asQuery(), "destination" to destination.asQuery(), "vehicle" to "car", "width" to "600", "height" to "400")
        return goongRequest { api.staticRoute(params) }.use { body ->
            require(body.contentType()?.type == "image") { "Goong chưa trả về ảnh tuyến đường." }
            body.bytes().also { require(it.size <= 5_000_000) { "Ảnh bản đồ vượt giới hạn kích thước." } }
        }
    }
    override suspend fun direction(origin: GeoPoint, destination: GeoPoint): MapRoute {
        requireConfigured()
        val params = mapOf("origin" to origin.asQuery(), "destination" to destination.asQuery(), "vehicle" to "car", "alternatives" to "false")
        return store.get("direction:$params", 900_000, validate = { it.asDirection() }) { api.direction(params) }.asDirection()
    }
    /** One origin and up to ten destinations, avoiding an accidental N x N request. */
    override suspend fun matrix(origin: GeoPoint, destinations: List<GeoPoint>): List<TravelEstimate?> {
        requireConfigured()
        require(destinations.size in 1..10) { "Chỉ so sánh tối đa 10 điểm mỗi lần." }
        val params = mapOf("origins" to origin.asQuery(), "destinations" to destinations.joinToString("|") { it.asQuery() }, "vehicle" to "car")
        val elements = store.get("matrix:$params", 900_000, validate = { body ->
            val elements = body.items("rows").firstOrNull()?.items("elements").orEmpty()
            require(elements.size == destinations.size) { "Ma trận khoảng cách trả thiếu kết quả." }
            elements.filter { it.text("status") == "OK" }.forEach {
                require(it.obj("distance")?.number("value") != null && it.obj("duration")?.number("value") != null) { "Kết quả so sánh thiếu khoảng cách hoặc thời gian." }
            }
        }) { api.matrix(params) }.items("rows").firstOrNull()?.items("elements").orEmpty()
        require(elements.size == destinations.size) { "Ma trận khoảng cách trả thiếu kết quả." }
        return elements.map { element ->
            if (element.text("status") != "OK") null
            else TravelEstimate(element.obj("distance")?.number("value") ?: error("Thiếu khoảng cách."),
                element.obj("duration")?.number("value") ?: error("Thiếu thời gian."))
        }
    }
    /** Keep the supported range bounded; real Goong V2 requests verified 3 and 10 points. */
    override suspend fun optimize(points: List<GeoPoint>): OptimizedRoute {
        requireConfigured()
        require(TripOptimizationPolicy.supports(points.size)) { "Chọn từ 3 đến 10 điểm để tối ưu lộ trình." }
        val params = mapOf("origin" to points.first().asQuery(), "destination" to points.last().asQuery(),
            "waypoints" to points.drop(1).dropLast(1).joinToString(";") { it.asQuery() }, "vehicle" to "car", "roundtrip" to "false")
        require(points.first() != points.last()) { "Điểm xuất phát và kết thúc phải khác nhau." }
        return store.get("trip:$params", 900_000, validate = { it.asOptimizedRoute(points.size) }) { api.trip(params) }.asOptimizedRoute(points.size)
    }
}
