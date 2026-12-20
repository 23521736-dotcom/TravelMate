package com.example.travelmate.domain

import com.example.travelmate.domain.model.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class ItineraryPlaceTest {
    @Test fun provinceComparisonHandlesAccentsAndPrefixesWithoutSubstringMatching() {
        assertTrue(sameProvince("Thành phố Hà Nội", "Ha Noi"))
        assertTrue(sameProvince("Tỉnh Lâm Đồng", "Lâm Đồng"))
        assertFalse(sameProvince("Hà Nội", "Hà Nam"))
        assertFalse(sameProvince("", ""))
    }
    @Test fun missingActivityDoesNotCreateAnInventedThroughRoute() {
        val a = TripActivity(id = "a", latitude = 21.0, longitude = 105.0)
        val b = TripActivity(id = "b")
        val c = a.copy(id = "c", latitude = 21.1)
        val d = a.copy(id = "d", latitude = 21.2)
        assertEquals(listOf("c" to "d"), itineraryPairs(listOf(a, b, c, d)).map { it.first.id to it.second.id })
    }
    @Test fun invalidCoordinatesAreExcludedFromMap() {
        assertNull(TripActivity(latitude = 100.0, longitude = 105.0).mapPoint())
        assertNull(TripActivity(latitude = 21.0).mapPoint())
    }
    @Test fun oldActivityJsonStillLoadsAndSelectedPlaceSurvivesRoundTrip() {
        assertNull(Json.decodeFromString<TripActivity>("""{"id":"old","location":"Hà Nội"}""").placeId)
        val activity = TripActivity(id = "new", placeId = "goong_abc", placeName = "Chùa Một Cột", province = "Hà Nội", latitude = 21.035, longitude = 105.834)
        assertEquals(activity, Json.decodeFromString<TripActivity>(Json.encodeToString(activity)))
    }
    @Test fun distanceHasCorrectUnitsAndHandlesIdenticalPoints() {
        val a = GeoPoint(21.0, 105.0)
        assertEquals(0.0, straightDistance(a, a), 0.0)
        assertTrue(straightDistance(a, GeoPoint(21.01, 105.0)) in 1100.0..1120.0)
    }
}
