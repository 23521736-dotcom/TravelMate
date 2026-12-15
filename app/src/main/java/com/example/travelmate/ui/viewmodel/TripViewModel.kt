package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripMember
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import javax.inject.Inject

data class TripUiState(
    val trips: List<Trip> = emptyList(),
    val tripsWithRoles: List<Pair<Trip, TripMember?>> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class TripViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TripUiState())
    val uiState: StateFlow<TripUiState> = _uiState.asStateFlow()
    private var tripsJob: Job? = null
    private var rolesJob: Job? = null
    private var rolesForTripIds: List<String> = emptyList()

    init {
        startObservingTrips()
    }

    /** Maintains a single live Room/Firestore subscription. Updates arrive through its listeners. */
    fun refreshTrips() {
        if (tripsJob?.isActive == true) {
            return
        }
        startObservingTrips()
    }

    private fun startObservingTrips() {
        if (tripsJob?.isActive == true) return
        tripsJob = viewModelScope.launch {
            val user = authRepository.getCurrentUser() ?: return@launch
            tripRepository.getUserTrips(user.uid).collect { result ->
                when (result) {
                    is NetworkResult.Loading -> {
                        if (_uiState.value.trips.isEmpty()) {
                            _uiState.update { it.copy(isLoading = true) }
                        }
                    }
                    is NetworkResult.Success -> {
                        val trips = result.data
                        _uiState.update { it.copy(isLoading = false, trips = trips, error = null) }
                        val tripIds = trips.map { it.id }
                        if (tripIds != rolesForTripIds) {
                            rolesForTripIds = tripIds
                            rolesJob?.cancel()
                            rolesJob = viewModelScope.launch {
                                val roles = trips.map { trip ->
                                    async {
                                        val memberResult = tripRepository.getTripMembers(trip.id).first {
                                            it is NetworkResult.Success || it is NetworkResult.Error
                                        }
                                        trip.id to (memberResult as? NetworkResult.Success)
                                            ?.data?.find { member -> member.userId == user.uid }
                                    }
                                }.awaitAll().toMap()

                                _uiState.update { state ->
                                    val tripsById = state.trips.associateBy { it.id }
                                    state.copy(tripsWithRoles = roles.mapNotNull { (id, role) ->
                                        tripsById[id]?.let { it to role }
                                    })
                                }
                            }
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = result.message) }
                    }
                }
            }
        }
    }
}
