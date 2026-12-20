package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.expenseTotals
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class ProfileStats(
    val totalTrips: Int? = null,
    val upcomingTrips: Int? = null,
    val totalReviews: Int? = null,
    val spent: Map<String, Double>? = null,
    val hasError: Boolean = false
)

/** Profile owns lifetime totals. Home observes only the selected trip's expenses. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileStatsViewModel @Inject constructor(auth: AuthRepository, trips: TripRepository, reviews: ReviewRepository) : ViewModel() {
    val uiState = auth.observeUser().map { it?.uid }.distinctUntilChanged().flatMapLatest { uid ->
        if (uid == null) flowOf(ProfileStats()) else combine(
            trips.getUserTrips(uid), trips.getAllExpenses(uid), reviews.getUserReviews(uid)
        ) { tripResult, expenses, reviewResult ->
            ProfileStats(
                totalTrips = (tripResult as? NetworkResult.Success)?.data?.size,
                upcomingTrips = (tripResult as? NetworkResult.Success)?.data?.count { it.getCalculatedStatus() == Trip.STATUS_UPCOMING },
                totalReviews = (reviewResult as? NetworkResult.Success)?.data?.size,
                spent = (expenses as? NetworkResult.Success)?.data?.let(::expenseTotals),
                hasError = tripResult is NetworkResult.Error || expenses is NetworkResult.Error || reviewResult is NetworkResult.Error
            )
        }.onStart { emit(ProfileStats()) }
    }.catch { emit(ProfileStats(hasError = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0), ProfileStats())
}
