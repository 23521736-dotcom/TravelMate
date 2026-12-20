package com.example.travelmate.domain.model

import java.text.Normalizer
import kotlin.math.*

data class PlaceSearchArea(val province: String, val center: GeoPoint, val label: String)
data class PlaceSuggestion(val id: String, val name: String, val address: String, val province: String, val distanceMeters: Double?)

fun sameProvince(first: String, second: String): Boolean {
    fun normalize(value: String) = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace('đ', 'd')
        .replace(Regex("^(tinh|thanh pho|tp\\.?)\\s+"), "").trim()
    return first.isNotBlank() && second.isNotBlank() && normalize(first) == normalize(second)
}

fun TripActivity.mapPoint(): GeoPoint? = runCatching {
    GeoPoint(latitude ?: return null, longitude ?: return null)
}.getOrNull()

fun straightDistance(a: GeoPoint, b: GeoPoint): Double {
    val lat = Math.toRadians(b.latitude - a.latitude)
    val lon = Math.toRadians(b.longitude - a.longitude)
    val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(lon / 2).pow(2)
    return 6_371_000 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Preserve gaps: never route through an activity whose position is unknown. */
fun itineraryPairs(activities: List<TripActivity>): List<Pair<TripActivity, TripActivity>> =
    activities.zipWithNext().filter { (a, b) -> a.mapPoint() != null && b.mapPoint() != null }
