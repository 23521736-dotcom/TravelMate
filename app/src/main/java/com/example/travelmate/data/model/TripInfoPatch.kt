package com.example.travelmate.data.model

import com.example.travelmate.domain.model.Trip

/** Changes are grouped where the fields describe one value, such as a destination or date range. */
internal class TripInfoPatch(private val before: Trip, private val after: Trip) {
    private val changes = mutableListOf<Pair<Map<String, Any?>, Map<String, Any?>>>()

    init {
        change(mapOf("name" to before.name), mapOf("name" to after.name))
        change(mapOf("description" to before.description), mapOf("description" to after.description))
        change(mapOf("budgetAmount" to before.budgetAmount), mapOf("budgetAmount" to after.budgetAmount))
        change(mapOf("visibility" to before.visibility), mapOf("visibility" to after.visibility))
        change(destination(before), destination(after))
        change(cancellation(before), cancellation(after))
        change(dates(before), dates(after))
    }

    val changesVisibility: Boolean get() = before.visibility != after.visibility
    val isEmpty: Boolean get() = changes.isEmpty()

    fun against(current: Trip, rawItinerary: List<*>): Map<String, Any?> {
        val currentValues = mapOf(
            "name" to current.name,
            "description" to current.description,
            "budgetAmount" to current.budgetAmount,
            "visibility" to current.visibility
        ) + destination(current) + cancellation(current) + dates(current)
        val patch = mutableMapOf<String, Any?>()
        for ((oldValues, newValues) in changes) {
            val unchanged = oldValues.all { (key, value) -> currentValues[key] == value }
            val alreadySaved = newValues.all { (key, value) -> currentValues[key] == value }
            if (alreadySaved) continue
            if (!unchanged) throw TripEditConflict("Thông tin chuyến đã thay đổi. Hãy tải lại và đối chiếu bản đang lưu.")
            patch.putAll(newValues)
        }
        if ("startDate" in patch || "endDate" in patch) {
            // An activity arriving after the confirmation must never be removed by a stale draft.
            if (current.itinerary != before.itinerary) {
                throw TripEditConflict("Lịch trình đã thay đổi. Hãy mở lại và kiểm tra các ngày trước khi lưu.")
            }
            patch["itinerary"] = after.itinerary.mapIndexed { index, day ->
                val existing = (rawItinerary.getOrNull(index) as? Map<*, *>)?.entries
                    ?.mapNotNull { (key, value) -> (key as? String)?.let { it to value } }?.toMap().orEmpty()
                existing + mapOf("dayNumber" to day.dayNumber, "date" to day.date, "activities" to (existing["activities"] ?: emptyList<Any>()))
            }
        }
        if (patch["status"] == "active") patch["status"] = Trip.getTripStatus(after.startDate, after.endDate)
        return patch
    }

    private fun change(old: Map<String, Any?>, new: Map<String, Any?>) {
        if (old != new) changes += old to new
    }

    private fun destination(trip: Trip) = mapOf(
        "destination" to trip.destination,
        "destinationId" to trip.destinationId,
        "destinationProvince" to trip.destinationProvince,
        "destinationLatitude" to trip.destinationLatitude,
        "destinationLongitude" to trip.destinationLongitude
    )

    private fun dates(trip: Trip) = mapOf(
        "startDate" to trip.startDate,
        "endDate" to trip.endDate,
        "durationDays" to trip.durationDays
    )

    private fun cancellation(trip: Trip) = mapOf("status" to if (trip.status == "cancelled") "cancelled" else "active")
}

internal class TripEditConflict(message: String) : IllegalStateException(message)
