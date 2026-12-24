package com.example.travelmate.domain

import com.example.travelmate.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class TripBudgetSummaryTest {
    private val trip = Trip(id = "qa", userId = "owner", name = "QA", currency = "USD", budgetAmount = 100.0)

    @Test fun dollarsStayInDollars() {
        val result = tripBudgetSummary(trip, listOf(Expense(amount = 10.0, currency = "USD")))
        assertEquals(90.0, result.remaining!!, .001)
        assertEquals(.1f, result.progress!!, .001f)
        assertNull(result.warningThreshold)
    }

    @Test fun mixedCurrenciesAreNeverCombined() {
        val result = tripBudgetSummary(trip, listOf(Expense(amount = 10.0, currency = "USD"), Expense(amount = 1000.0)))
        assertEquals(2, result.totals.size)
        assertNull(result.remaining)
        assertNull(result.warningThreshold)
    }

    @Test fun exactThresholdsAndOverspendAreHandled() {
        for ((amount, threshold) in listOf(79.99 to null, 80.0 to 80, 99.0 to 80, 100.0 to 100, 125.0 to 100)) {
            val summary = tripBudgetSummary(trip, listOf(Expense(amount = amount, currency = "USD")))
            assertEquals(threshold, summary.warningThreshold)
            assertTrue(summary.progress!! in 0f..1f)
        }
    }

    @Test fun noBudgetOrInvalidAmountsNeverTriggerWarnings() {
        assertNull(tripBudgetSummary(trip.copy(budgetAmount = 0.0), emptyList()).warningThreshold)
        assertNull(tripBudgetSummary(trip, listOf(Expense(amount = Double.NaN, currency = "USD"))).remaining)
        assertNull(tripBudgetSummary(trip.copy(budgetAmount = Double.POSITIVE_INFINITY), emptyList()).remaining)
    }

    @Test fun warningIdIsStableAndRoutesToTrip() {
        val rows = listOf(Expense(amount = 85.0, currency = "USD"))
        val first = tripBudgetWarning(trip, rows, "owner")!!
        val later = tripBudgetWarning(trip.copy(name = "Changed name"), rows, "owner")!!
        assertEquals(first.id, later.id)
        assertEquals(trip.id, first.tripId)
        assertNotEquals(first.id, tripBudgetWarning(trip, listOf(Expense(amount = 110.0, currency = "USD")), "owner")!!.id)
        assertNull(tripBudgetWarning(trip, rows, "editor"))
    }
}
