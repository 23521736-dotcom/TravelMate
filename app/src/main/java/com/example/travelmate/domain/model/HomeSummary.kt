package com.example.travelmate.domain.model

import java.time.*
import java.time.temporal.ChronoUnit

/** Calendar dates are inclusive, including the entire checkout/end day. Invalid dates stay unknown. */
fun calendarTripStatus(start: Long, end: Long, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String? {
    if (start <= 0 || end < start) return null
    val first = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
    val last = Instant.ofEpochMilli(end).atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    return when { today < first -> Trip.STATUS_UPCOMING; today > last -> Trip.STATUS_COMPLETED; else -> Trip.STATUS_ONGOING }
}

fun Trip.statusAt(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String? =
    if (status == "cancelled") "cancelled" else calendarTripStatus(startDate, endDate, now, zone)

fun selectHomeTrip(trips: List<Trip>, preferred: String?, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Trip? {
    // A selected trip can be historical or need its dates repaired. Do not hide its tools.
    trips.firstOrNull { it.id.isNotBlank() && it.id == preferred }?.let { return it }
    val valid = trips.filter { it.id.isNotBlank() && it.statusAt(now, zone) != null }
    val eligible = valid.filter { it.statusAt(now, zone) in listOf(Trip.STATUS_UPCOMING, Trip.STATUS_ONGOING) }
    return eligible.sortedWith(compareBy<Trip> {
        if (it.statusAt(now, zone) == Trip.STATUS_ONGOING) 0 else 1
    }.thenBy { it.startDate }.thenBy { it.id }).firstOrNull()
        ?: valid.maxByOrNull { it.endDate }
}

fun tripDayIndex(trip: Trip, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Int {
    if (trip.statusAt(today.atStartOfDay(zone).toInstant(), zone) != Trip.STATUS_ONGOING) return 0
    return ChronoUnit.DAYS.between(Instant.ofEpochMilli(trip.startDate).atZone(zone).toLocalDate(), today).toInt()
        .coerceAtLeast(0)
}

fun activityMinute(value: String): Int? {
    val match = Regex("^(\\d{1,2}):(\\d{2})(?:\\s*(SA|CH|AM|PM))?$", RegexOption.IGNORE_CASE).matchEntire(value.trim()) ?: return null
    val h = match.groupValues[1].toInt(); val m = match.groupValues[2].toInt(); val suffix = match.groupValues[3].uppercase()
    if (m !in 0..59 || (if (suffix.isEmpty()) h !in 0..23 else h !in 1..12)) return null
    return (if (suffix.isEmpty()) h else h % 12 + if (suffix in listOf("CH", "PM")) 12 else 0) * 60 + m
}

fun nextHomeActivity(activities: List<TripActivity>, minute: Int?): TripActivity? {
    val pending = activities.filter { !it.done }
    return if (minute == null) pending.minByOrNull { activityMinute(it.time) ?: Int.MAX_VALUE } else pending.filter { activityMinute(it.time)?.let { time -> time >= minute } == true }
        .minByOrNull { activityMinute(it.time)!! }
}

fun homePersonalized(destinations: List<Destination>, interests: List<Category>): List<Destination> =
    destinations.distinctBy { it.id }.filter { d -> d.categories.any { it in interests } }
        .sortedByDescending { d -> d.categories.count { it in interests } }.take(4)

fun expenseTotals(expenses: List<Expense>): Map<String, Double> = expenses.filter { it.amount.isFinite() }
    .groupBy { it.currency.trim().uppercase().ifBlank { "Chưa rõ tiền tệ" } }.mapValues { (_, rows) -> rows.sumOf { it.amount } }
