package com.example.travelmate.domain

import com.example.travelmate.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class MediaLibraryPolicyTest {
    @Test fun oldImagesHaveStableIdsWithoutInventedMetadata() {
        val first = legacyPhoto("trip", "Hanoi", "https://example.com/old.jpg")
        assertEquals(first.id, legacyPhoto("trip", "New title", first.url).id)
        assertNotEquals(first.id, legacyPhoto("other", "Hanoi", first.url).id)
        assertNull(first.createdAt)
        assertNull(first.uploadedBy)
        assertNull(first.uploadedByName)
    }
    @Test fun mergeDeduplicatesWithinTripAndPreservesOtherTripAssociation() {
        val a = MediaPhoto("a", "trip", url = "https://example.com/photo", createdAt = 20)
        val b = a.copy(id = "b", url = "https://example.com/new", createdAt = 30)
        val old = legacyPhoto("trip", "", "https://example.com/old")
        assertEquals(listOf(b, a, old), sortMedia(listOf(old, a, b, a)))
        assertEquals(2, sortMedia(listOf(a, a.copy(tripId = "other"))).size)
    }
    @Test fun legacyMonthlyBudgetDefaultsToVndButNeverConvertsDollars() {
        val budget = MonthlyBudget(amount = 1_000_000.0)
        assertEquals("VND", budget.currency)
        val rows = listOf(Expense(amount = 10.0, currency = "USD"), Expense(amount = 1000.0, currency = "VND"))
        val summary = currencyBudgetSummary(budget.currency, budget.amount, rows)
        assertEquals(1000.0, summary.spentInBudgetCurrency, .01)
        assertNull(summary.remaining)
        assertNull(summary.warningThreshold)
    }
    @Test fun aSingleCurrencyBudgetHasCorrectRemainderAndKeepsDecimals() {
        val summary = currencyBudgetSummary("USD", 100.5, listOf(Expense(amount = 10.25, currency = "USD")))
        assertEquals(90.25, summary.remaining!!, .0001)
        assertFalse(currencyBudgetSummary("USD", Double.NaN, emptyList()).comparable)
    }
    @Test fun cancelledTripCannotBeMadeOngoingByItsDates() {
        val now = System.currentTimeMillis()
        val trip = Trip(startDate = now - 86_400_000, endDate = now + 86_400_000, status = "cancelled")
        assertEquals("cancelled", trip.getCalculatedStatus())
    }
}
