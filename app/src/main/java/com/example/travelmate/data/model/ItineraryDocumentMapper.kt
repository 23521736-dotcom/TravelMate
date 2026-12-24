package com.example.travelmate.data.model

import com.example.travelmate.domain.model.ItineraryDay
import com.example.travelmate.domain.model.TripActivity

/** Preserve fields written by other versions when replacing the nested Firestore array. */
internal fun itineraryDocuments(days: List<ItineraryDay>, previous: List<*>): List<Map<String, Any?>> {
    val previousDays = previous.map(::stringFields)
    return days.mapIndexed { index, day ->
        val raw = previousDays.getOrNull(index).orEmpty()
        val activities = (raw["activities"] as? List<*>).orEmpty().map(::stringFields)
            .associateBy { it["id"] }
        raw + mapOf(
            "dayNumber" to day.dayNumber,
            "date" to day.date,
            "activities" to day.activities.map { activity -> activities[activity.id].orEmpty() + activity.fields() }
        )
    }
}

private fun stringFields(value: Any?): Map<String, Any?> =
    (value as? Map<*, *>)?.entries?.mapNotNull { (key, field) ->
        (key as? String)?.let { it to field }
    }?.toMap().orEmpty()

private fun TripActivity.fields(): Map<String, Any?> = mapOf(
    "id" to id,
    "time" to time,
    "title" to title,
    "location" to location,
    "note" to note,
    "timeFixed" to timeFixed,
    "type" to type,
    "imageUrl" to imageUrl,
    "isDone" to done,
    "linkedExpenseId" to linkedExpenseId,
    "latitude" to latitude,
    "longitude" to longitude,
    "placeId" to placeId,
    "placeName" to placeName,
    "province" to province
)
