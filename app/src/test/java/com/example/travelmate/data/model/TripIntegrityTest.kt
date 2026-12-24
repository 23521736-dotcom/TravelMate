package com.example.travelmate.data.model

import com.example.travelmate.domain.model.ItineraryDay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripActivity
import org.junit.Assert.*
import org.junit.Test

class TripIntegrityTest {
    private val day = ItineraryDay(dayNumber = 1, date = 1_000L, activities = listOf(TripActivity(id = "walk", title = "Walk")))
    private val trip = Trip(id = "trip", name = "Old", startDate = 1_000, endDate = 2_000, itinerary = listOf(day))

    @Test fun renamingWritesOnlyNameEvenIfPhotosAndItineraryChanged() {
        val latest = trip.copy(
            galleryUrls = listOf("new-photo"),
            coverImageUrl = "new-cover",
            userId = "new-owner",
            itinerary = listOf(day.copy(activities = listOf(TripActivity(id = "new"))))
        )
        val patch = TripInfoPatch(trip, trip.copy(name = "New")).against(latest, emptyList<Any>())
        assertEquals(mapOf("name" to "New"), patch)
    }

    @Test fun editingSameFieldElsewhereConflictsAndAcceptedRetryIsIdempotent() {
        val patch = TripInfoPatch(trip, trip.copy(name = "Mine"))
        assertThrows(TripEditConflict::class.java) { patch.against(trip.copy(name = "Theirs"), emptyList<Any>()) }
        assertTrue(patch.against(trip.copy(name = "Mine"), emptyList<Any>()).isEmpty())
    }

    @Test fun dateChangeRejectsNewActivitiesAndPreservesRawFieldsAfterConfirmation() {
        val rawActivities = listOf(mapOf("id" to "walk", "extra" to "keep"))
        val raw = listOf(mapOf("dayNumber" to 1, "activities" to rawActivities, "weatherSummary" to "keep"))
        val patch = TripInfoPatch(trip, trip.copy(startDate = 2_000, endDate = 3_000, itinerary = listOf(day.copy(date = 2_000))))
        assertThrows(TripEditConflict::class.java) { patch.against(trip.copy(itinerary = listOf(day.copy(activities = emptyList()))), raw) }
        val changes = patch.against(trip, raw)
        val saved = (changes["itinerary"] as List<*>).single() as Map<*, *>
        assertEquals("keep", saved["weatherSummary"])
        assertEquals(rawActivities, saved["activities"])
    }

    @Test fun updatingAnActivityKeepsUnknownFieldsAndExpenseLink() {
        val activity = day.activities.single().copy(linkedExpenseId = "expense")
        val raw = listOf(mapOf("activities" to listOf(mapOf("id" to "walk", "providerData" to "legacy"))))
        val saved = itineraryDocuments(listOf(day.copy(activities = listOf(activity.copy(done = true)))), raw).single()
        val result = (saved["activities"] as List<*>).single() as Map<*, *>
        assertEquals("legacy", result["providerData"])
        assertEquals("expense", result["linkedExpenseId"])
        assertEquals(true, result["isDone"])
    }
}
