package com.example.travelmate.data.remote.goong

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class GoongResponseMapperTest {
    private fun body(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test fun scopedSuggestionKeepsDistanceWithoutInventingCoordinates() {
        val item = body("""{"place_id":"abc","description":"Chùa Một Cột, Hà Nội","compound":{"province":"Hà Nội"},"distance_meters":195}""")
        val result = item.asAreaSuggestion("Thành phố Hà Nội")!!
        assertEquals(195.0, result.distanceMeters!!, 0.0)
        assertNull(item.asAreaSuggestion("Hải Phòng"))
    }
    @Test fun missingProvinceAndNegativeDistanceAreNotPresentedAsValidResults() {
        assertNull(body("""{"place_id":"abc"}""").asAreaSuggestion("Hà Nội"))
        val item = body("""{"place_id":"abc","compound":{"province":"Hà Nội"},"distance_meters":-1}""")
        assertNull(item.asAreaSuggestion("Hà Nội")!!.distanceMeters)
    }

    @Test fun predictionHasNamespacedIdWithoutInventingRatingOrCoordinates() {
        val prediction = body("""{"place_id":"abc","description":"Hồ Hoàn Kiếm, Hà Nội","structured_formatting":{"main_text":"Hồ Hoàn Kiếm"}}""").asPrediction()!!
        assertEquals("goong_abc", prediction.id)
        assertEquals("Hồ Hoàn Kiếm", prediction.name)
        assertEquals(0.0, prediction.rating, 0.0)
        assertTrue(prediction.imageUrls.isEmpty())
    }

    @Test fun malformedPredictionWithoutIdIsIgnored() {
        assertNull(body("""{"description":"missing id"}""").asPrediction())
    }

    @Test fun detailUsesLatitudeLongitudeInCorrectOrderAndAddressAsNameFallback() {
        val place = body("""{"place_id":"abc","formatted_address":"Hồ Hoàn Kiếm, Hà Nội","geometry":{"location":{"lat":21.028,"lng":105.852}}}""").asGoongDestination()
        assertEquals("goong_abc", place.id)
        assertEquals(21.028, place.latitude, 0.00001)
        assertEquals(105.852, place.longitude, 0.00001)
        assertEquals("Hồ Hoàn Kiếm", place.name)
    }

    @Test(expected = IllegalArgumentException::class) fun invalidCoordinatesAreRejected() {
        body("""{"place_id":"abc","geometry":{"location":{"lat":105,"lng":21}}}""").asGoongDestination()
    }

    @Test(expected = com.example.travelmate.domain.model.MapServiceException::class) fun quotaErrorIsNotAcceptedAsSuccess() {
        body("""{"status":"OVER_QUERY_LIMIT"}""").checkGoongStatus()
    }

    @Test fun routeAggregatesEveryLegRatherThanOnlyFirstLeg() {
        val route = body("""{"routes":[{"overview_polyline":{"points":"abc"},"legs":[{"distance":{"value":120},"duration":{"value":30}},{"distance":{"value":200},"duration":{"value":50}}]}]}""").asDirection()
        assertEquals(320.0, route.estimate.meters, 0.0)
        assertEquals(80.0, route.estimate.seconds, 0.0)
    }

    @Test(expected = IllegalStateException::class) fun noRouteIsReportedAsError() {
        body("""{"routes":[]}""").asDirection()
    }
    @Test fun tripOrderMapsBackToOriginalActivities() {
        val optimized = body("""{"trips":[{"geometry":"abc","distance":1000,"duration":200}],"waypoints":[{"waypoint_index":0},{"waypoint_index":2},{"waypoint_index":1}]}""").asOptimizedRoute(3)
        assertEquals(listOf(0, 2, 1), optimized.originalIndices)
    }
    @Test(expected = IllegalArgumentException::class) fun duplicateTripIndicesAreRejected() {
        body("""{"trips":[{"geometry":"abc","distance":1000,"duration":200}],"waypoints":[{"waypoint_index":0},{"waypoint_index":0}]}""").asOptimizedRoute(2)
    }
}
