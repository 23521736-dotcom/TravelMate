package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.HotelDetails
import com.example.travelmate.domain.model.Stay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.repository.HotelRepository
import com.example.travelmate.domain.repository.StayRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StayUiState(
    val trip: Trip? = null,
    val hotel: HotelDetails? = null,
    val stays: List<Stay> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val error: String? = null,
    val saved: Stay? = null,
    val criteria: com.example.travelmate.domain.model.StaySearchCriteria? = null
)

@HiltViewModel
class StayViewModel @Inject constructor(
    private val stayRepository: StayRepository,
    private val tripRepository: TripRepository,
    private val hotelRepository: HotelRepository,
    private val session: HotelSearchSession
) : ViewModel() {
    private val _uiState = MutableStateFlow(StayUiState())
    val uiState: StateFlow<StayUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null
    private var contextJob: Job? = null

    private var observedTrip: String? = null
    fun observe(tripId: String, force: Boolean = false) {
        if (observeJob?.isActive == true && observedTrip == tripId && !force) return
        observeJob?.cancel()
        observedTrip = tripId
        observeJob = viewModelScope.launch {
            stayRepository.observeStays(tripId).collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> _uiState.update {
                        it.copy(stays = result.data, isLoading = false, error = null)
                    }
                    is NetworkResult.Error -> _uiState.update {
                        it.copy(isLoading = false, error = result.message)
                    }
                }
            }
        }
    }

    fun loadShortlistContext(tripId: String, hotelId: String) {
        if (contextJob?.isActive == true) return
        contextJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val tripResult = tripRepository.getTripById(tripId).first {
                    it is NetworkResult.Success || it is NetworkResult.Error
                }
                val trip = (tripResult as? NetworkResult.Success)?.data
                    ?: error((tripResult as? NetworkResult.Error)?.message ?: "Không tải được chuyến đi.")
                val hotelResult = hotelRepository.getDetails(hotelId).first {
                    it is NetworkResult.Success || it is NetworkResult.Error
                }
                val hotel = (hotelResult as? NetworkResult.Success)?.data
                    ?: error((hotelResult as? NetworkResult.Error)?.message ?: "Không tải được thông tin khách sạn.")
                _uiState.update { it.copy(trip = trip, hotel = hotel, criteria = session.get(tripId), isLoading = false, error = null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoading = false, error = error.message ?: "Không tải được dữ liệu.") }
            }
        }
    }

    fun saveShortlist(guests: Int, rooms: Int, notes: String, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        if (_uiState.value.isSaving) return@launch
        val trip = _uiState.value.trip
        val hotel = _uiState.value.hotel?.hotel
        if (trip == null || hotel == null) {
            _uiState.update { it.copy(error = "Thiếu thông tin chuyến đi hoặc khách sạn.") }
            onDone(false)
            return@launch
        }
        if (trip.startDate <= 0L || trip.endDate <= trip.startDate) {
            _uiState.update { it.copy(error = "Chuyến đi chưa có ngày hợp lệ.") }
            onDone(false)
            return@launch
        }

        val stay = Stay(
            tripId = trip.id,
            placeId = hotel.id,
            placeName = hotel.name,
            placeType = hotel.type ?: "Hotel",
            address = hotel.address,
            imageUrl = hotel.imageUrl,
            latitude = hotel.latitude,
            longitude = hotel.longitude,
            checkInAt = _uiState.value.criteria?.checkIn?.let { java.time.LocalDate.parse(it).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() } ?: trip.startDate,
            checkOutAt = _uiState.value.criteria?.checkOut?.let { java.time.LocalDate.parse(it).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() } ?: trip.endDate,
            guests = guests.coerceIn(1, 32),
            rooms = rooms.coerceIn(1, 8),
            childrenAges = _uiState.value.criteria?.childrenAges.orEmpty(),
            phone = _uiState.value.hotel?.phone,
            website = _uiState.value.hotel?.website,
            status = Stay.STATUS_SHORTLIST,
            notes = notes.trim().takeIf(String::isNotEmpty),
            addToItinerary = false,
            addToExpenses = false
        )
        _uiState.update { it.copy(isSaving = true, error = null) }
        stayRepository.saveStay(stay).collect { result ->
            when (result) {
                is NetworkResult.Success -> {
                    _uiState.update { state ->
                        state.copy(saved = result.data, isSaving = false, error = null)
                    }
                    onDone(true)
                }
                is NetworkResult.Error -> {
                    _uiState.update { it.copy(isSaving = false, error = result.message) }
                    onDone(false)
                }
                is NetworkResult.Loading -> _uiState.update { it.copy(isSaving = true) }
            }
        }
    }

    fun update(stay: Stay, onDone: () -> Unit) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                when (val result = stayRepository.saveStay(stay).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> { _uiState.update { it.copy(stays = it.stays.map { row -> if (row.id == stay.id) result.data else row }) }; onDone() }
                    is NetworkResult.Error -> _uiState.update { it.copy(error = result.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(error = e.message ?: "Không lưu được chỗ ở.") } }
            finally { _uiState.update { it.copy(isSaving = false) } }
        }
    }

    fun delete(tripId: String, stayId: String, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        _uiState.update { it.copy(isDeleting = true, error = null) }
        stayRepository.deleteStay(tripId, stayId).collect { result ->
            when (result) {
                is NetworkResult.Success -> {
                    _uiState.update { it.copy(isDeleting = false, stays = it.stays.filterNot { stay -> stay.id == stayId }) }
                    onDone(true)
                }
                is NetworkResult.Error -> {
                    _uiState.update { it.copy(isDeleting = false, error = result.message) }
                    onDone(false)
                }
                is NetworkResult.Loading -> Unit
            }
        }
    }
}
