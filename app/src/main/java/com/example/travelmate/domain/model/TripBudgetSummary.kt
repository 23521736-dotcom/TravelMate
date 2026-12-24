package com.example.travelmate.domain.model

import java.util.UUID

data class TripBudgetSummary(
    val currency: String,
    val budget: Double,
    val totals: Map<String, Double>,
    val spentInBudgetCurrency: Double,
    val comparable: Boolean
) {
    val remaining: Double? get() = if (comparable && budget > 0) budget - spentInBudgetCurrency else null
    val progress: Float? get() = if (remaining != null) (spentInBudgetCurrency / budget).coerceIn(0.0, 1.0).toFloat() else null
    val warningThreshold: Int? get() = when {
        remaining == null -> null
        spentInBudgetCurrency >= budget -> 100
        spentInBudgetCurrency >= budget * .8 -> 80
        else -> null
    }
}

/** Amounts remain in their original currency until an explicit exchange-rate feature exists. */
fun tripBudgetSummary(trip: Trip?, expenses: List<Expense>): TripBudgetSummary {
    return currencyBudgetSummary(trip?.currency.orEmpty(), trip?.budgetAmount ?: 0.0, expenses)
}

fun currencyBudgetSummary(budgetCurrency: String, amount: Double, expenses: List<Expense>): TripBudgetSummary {
    val currency = budgetCurrency.trim().uppercase()
    val totals = expenseTotals(expenses)
    val valid = expenses.all { it.amount.isFinite() } && totals.values.all { it.isFinite() }
    val budget = amount
    return TripBudgetSummary(
        currency = currency,
        budget = budget,
        totals = totals,
        spentInBudgetCurrency = totals[currency]?.takeIf { it.isFinite() } ?: 0.0,
        comparable = currency.isNotBlank() && budget.isFinite() && budget >= 0 && valid && totals.keys.all { it == currency }
    )
}

/** Stable IDs preserve the read state when the same budget is observed again. */
fun tripBudgetWarning(trip: Trip, expenses: List<Expense>, viewerUid: String?): Notification? {
    if (trip.id.isBlank() || viewerUid.isNullOrBlank() || viewerUid != trip.userId) return null
    val summary = tripBudgetSummary(trip, expenses)
    val threshold = summary.warningThreshold ?: return null
    val key = "budget:${trip.id}:${summary.currency}:${summary.budget}:$threshold"
    return Notification(
        id = UUID.nameUUIDFromBytes(key.toByteArray(Charsets.UTF_8)).toString(),
        userId = viewerUid,
        title = if (threshold == 100) "Đã dùng hết ngân sách chuyến đi" else "Cảnh báo ngân sách chuyến đi",
        message = "Bạn đã dùng ít nhất $threshold% ngân sách của chuyến đi ${trip.name}.",
        type = "budget",
        tripId = trip.id,
        imageUrl = trip.coverImageUrl.takeIf { it.isNotBlank() }
    )
}
