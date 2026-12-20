package com.example.travelmate.domain

import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.viewmodel.HomeUiState
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class HomeSummaryTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun date(value: String) = LocalDate.parse(value).atStartOfDay(zone).toInstant().toEpochMilli()
    private val noon = Instant.parse("2026-12-15T05:00:00Z")
    private fun trip(id: String, start: String, end: String) = Trip(id = id, startDate = date(start), endDate = date(end))

    @Test fun endDateIsInclusiveUntilLocalMidnight() {
        val t = trip("a", "2026-12-14", "2026-12-15")
        assertEquals(Trip.STATUS_ONGOING, calendarTripStatus(t.startDate, t.endDate, Instant.parse("2026-12-15T16:59:59Z"), zone))
        assertEquals(Trip.STATUS_COMPLETED, calendarTripStatus(t.startDate, t.endDate, Instant.parse("2026-12-15T17:00:00Z"), zone))
    }
    @Test fun invalidDatesAreNotAutomaticallyChosen() {
        assertNull(calendarTripStatus(0, 0, noon, zone))
        assertNull(calendarTripStatus(date("2026-12-15"), date("2026-12-14"), noon, zone))
        assertNull(selectHomeTrip(listOf(Trip(id = "invalid")), null, noon, zone))
    }
    @Test fun ongoingHasPriorityOverUpcomingAndCompleted() {
        val trips = listOf(trip("upcoming", "2026-12-16", "2026-12-17"), trip("past", "2026-12-01", "2026-12-02"), trip("ongoing", "2026-12-14", "2026-12-15"))
        assertEquals("ongoing", selectHomeTrip(trips, null, noon, zone)?.id)
        assertEquals("upcoming", selectHomeTrip(trips, "upcoming", noon, zone)?.id)
        assertEquals("ongoing", selectHomeTrip(trips, "deleted", noon, zone)?.id)
    }
    @Test fun earliestUpcomingTripIsSelectedAndOldPreferenceExpires() {
        val a = trip("later", "2026-12-20", "2026-12-21")
        val b = trip("next", "2026-12-16", "2026-12-17")
        assertEquals("next", selectHomeTrip(listOf(a, b), "completed", noon, zone)?.id)
    }
    @Test fun completedTripsStillProvideHomeContextWhenNoFutureTripExists() {
        val older = trip("older", "2026-11-01", "2026-11-05")
        val recent = trip("recent", "2026-12-01", "2026-12-10")
        assertEquals("recent", selectHomeTrip(listOf(older, recent), null, noon, zone)?.id)
        assertEquals("recent", selectHomeTrip(listOf(older, recent), "deleted", noon, zone)?.id)
    }
    @Test fun explicitSelectionCanReviewCompletedTripsAndRepairInvalidDates() {
        val ongoing = trip("ongoing", "2026-12-14", "2026-12-16")
        val past = trip("past", "2026-12-01", "2026-12-02")
        val invalid = Trip(id = "missing-date")
        assertEquals("past", selectHomeTrip(listOf(ongoing, past, invalid), "past", noon, zone)?.id)
        assertEquals("missing-date", selectHomeTrip(listOf(ongoing, past, invalid), "missing-date", noon, zone)?.id)
        assertEquals("ongoing", selectHomeTrip(listOf(ongoing, past, invalid), null, noon, zone)?.id)
    }
    @Test fun reviewingFinishedOrUndatedTripsStartsAtFirstDay() {
        assertEquals(0, tripDayIndex(trip("past", "2026-12-01", "2026-12-02"), LocalDate.parse("2026-12-15"), zone))
        assertEquals(0, tripDayIndex(Trip(id = "invalid"), LocalDate.parse("2026-12-15"), zone))
    }
    @Test fun timeParserSupportsVietnameseAnd24HourTimes() {
        assertEquals(0, activityMinute("12:00 SA"))
        assertEquals(12 * 60, activityMinute("12:00 CH"))
        assertEquals(14 * 60 + 30, activityMinute("02:30 PM"))
        assertEquals(23 * 60 + 59, activityMinute("23:59"))
        assertNull(activityMinute("24:00"))
        assertNull(activityMinute("00:30 AM"))
        assertNull(activityMinute("09:60"))
    }
    @Test fun nextActivitySkipsDoneAndPastAndSortsByTime() {
        val rows = listOf(TripActivity(id = "late", time = "17:00"), TripActivity(id = "done", time = "13:00", done = true), TripActivity(id = "early", time = "08:00"), TripActivity(id = "next", time = "14:00"))
        assertEquals("next", nextHomeActivity(rows, 12 * 60)?.id)
        assertNull(nextHomeActivity(rows, 18 * 60))
        assertEquals("early", nextHomeActivity(rows, null)?.id)
    }
    @Test fun incompleteItineraryDoesNotPretendLastExistingDayIsToday() {
        val t = trip("a", "2026-12-13", "2026-12-16").copy(itinerary = listOf(ItineraryDay()))
        val index = tripDayIndex(t, LocalDate.parse("2026-12-15"), zone)
        assertEquals(2, index)
        assertNull(t.itinerary.getOrNull(index))
        assertEquals(0, tripDayIndex(t, LocalDate.parse("2026-12-01"), zone))
    }
    @Test fun interestsOnlyIncludeMatchesAndRemoveDuplicates() {
        val beach = Destination(id = "beach", categoryTags = listOf("BEACH"))
        val city = Destination(id = "city", categoryTags = listOf("CULTURE", "HISTORY"))
        assertEquals(listOf("city"), homePersonalized(listOf(beach, city, city), listOf(Category.CULTURE)).map { it.id })
        assertTrue(homePersonalized(listOf(beach), emptyList()).isEmpty())
    }
    @Test fun currenciesAreNeverAddedTogetherOrImplicitlyConverted() {
        val totals = expenseTotals(listOf(Expense(amount = 100_000.0), Expense(amount = 50_000.0, currency = "vnd "), Expense(amount = 10.0, currency = "USD")))
        assertEquals(mapOf("VND" to 150_000.0, "USD" to 10.0), totals)
    }
    @Test fun changingTripClearsDependentDataAndRoleAtomically() {
        val previous = HomeUiState(selectedTrip = Trip(id = "old"), stays = listOf(Stay(id = "stay")), expenses = listOf(Expense()), canEdit = true, staysLoaded = true, expensesLoaded = true)
        val changed = previous.select(Trip(id = "new"))
        assertTrue(changed.stays.isEmpty())
        assertTrue(changed.expenses.isEmpty())
        assertFalse(changed.canEdit)
        assertFalse(changed.staysLoaded)
        assertFalse(changed.expensesLoaded)
        assertEquals(previous.stays, previous.select(Trip(id = "old")).stays)
        assertNull(previous.select(null).selectedTrip)
    }
}
