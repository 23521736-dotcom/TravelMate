package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Destination
import com.example.travelmate.domain.model.ItineraryDay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.domain.repository.GeoapifyRepository
import com.example.travelmate.util.NetworkResult
import com.example.travelmate.util.normalizeVietnamese
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

data class PlanTripUiState(
    val step: Int = 1,
    val tripName: String = "",
    val destination: String = "",
    val destinationId: String = "",
    val coverImageUrl: String = "",
    val destinations: List<Destination> = emptyList(),
    val filteredDestinations: List<Destination> = emptyList(),
    val description: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val durationDays: Int = 0,
    val currency: String = "VND",
    val budgetAmount: String = "0",
    val budgetLevel: String = "Mid-range",
    val isLoading: Boolean = false,
    val isResolvingDestination: Boolean = false,
    val isSuccess: Boolean = false,
    val createdTripId: String? = null,
    val error: String? = null
)

@HiltViewModel
class PlanTripViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val authRepository: AuthRepository,
    private val destinationRepository: DestinationRepository,
    private val placeSearchRepository: com.example.travelmate.domain.repository.PlaceSearchRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlanTripUiState())
    val uiState: StateFlow<PlanTripUiState> = _uiState.asStateFlow()

    private var geoapifyJob: Job? = null

    init {
        fetchDestinations()
    }

    private fun fetchDestinations() {
        viewModelScope.launch {
            destinationRepository.getSavedOfflineDestinations().collect { result ->
                if (result is NetworkResult.Success) {
                    val savedDestinations = result.data
                    if (savedDestinations.isNotEmpty()) {
                        _uiState.update { it.copy(destinations = savedDestinations) }
                    } else {
                        // Fallback if no saved offline places
                        val all = destinationRepository.getDestinations().first()
                        if (all is NetworkResult.Success) {
                            _uiState.update { it.copy(destinations = all.data) }
                        }
                    }
                }
            }
        }
    }

    fun onTripNameChange(name: String) = _uiState.update { it.copy(tripName = name, error = null) }
    
    fun onDestinationQueryChange(query: String) {
        if (_uiState.value.destination == query) return
        selectedPlace = null
        val normalizedQuery = query.normalizeVietnamese()
        _uiState.update { state ->
            val localFiltered = if (query.isEmpty()) emptyList() 
            else state.destinations.filter { 
                it.name.normalizeVietnamese().contains(normalizedQuery) || 
                it.location.normalizeVietnamese().contains(normalizedQuery) 
            }
            state.copy(destination = query, destinationId = "", coverImageUrl = "", isResolvingDestination = false, filteredDestinations = localFiltered, error = null)
        }

        geoapifyJob?.cancel()
        selectionJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length >= 3) {
            geoapifyJob = viewModelScope.launch {
                delay(500)
                placeSearchRepository.search(trimmed).collect { result ->
                    if (result is NetworkResult.Success) {
                        _uiState.update { state ->
                            val currentFiltered = state.filteredDestinations.filter { !it.id.startsWith("geoapify_") && !it.id.startsWith("goong_") }
                            state.copy(filteredDestinations = (currentFiltered + result.data).distinctBy { it.id })
                        }
                    } else if (result is NetworkResult.Error) {
                        _uiState.update { it.copy(error = result.message) }
                    }
                }
            }
        }
    }

    private var selectedPlace: Destination? = null
    private var selectionJob: Job? = null
    fun selectDestination(dest: Destination) {
        geoapifyJob?.cancel()
        selectionJob?.cancel()
        if (dest.id.startsWith("goong_")) {
            _uiState.update { it.copy(destination = dest.name, destinationId = "", isResolvingDestination = true, error = null) }
            selectionJob = viewModelScope.launch {
                destinationRepository.resolveDestination(dest.id).collect { result ->
                    when (result) {
                        is NetworkResult.Success -> applySelectedDestination(result.data)
                        is NetworkResult.Error -> _uiState.update { it.copy(error = result.message, isResolvingDestination = false) }
                        is NetworkResult.Loading -> Unit
                    }
                }
            }
        } else applySelectedDestination(dest)
    }

    private fun applySelectedDestination(dest: Destination) {
        selectedPlace = dest
        _uiState.update { it.copy(
            destination = dest.name, 
            destinationId = dest.id,
            isResolvingDestination = false,
            coverImageUrl = dest.coverImage ?: dest.imageUrls.firstOrNull() ?: "",
            filteredDestinations = emptyList(),
            error = null
        )}
    }

    fun onDescriptionChange(desc: String) = _uiState.update { it.copy(description = desc) }

    fun onDatesChange(start: String, end: String) {
        val duration = calculateDuration(start, end)
        _uiState.update { it.copy(startDate = start, endDate = end, durationDays = duration, error = null) }
    }

    private fun calculateDuration(start: String, end: String): Int {
        if (start.isEmpty() || end.isEmpty()) return 0
        return try {
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
            val startDate = sdf.parse(start)
            val endDate = sdf.parse(end)
            if (startDate != null && endDate != null) {
                val diff = endDate.time - startDate.time
                val days = (diff / (1000 * 60 * 60 * 24)).toInt() + 1
                if (days > 1) days else if (endDate.time > startDate.time) 2 else 0
            } else 0
        } catch (e: Exception) {
            0
        }
    }

    fun onCurrencyChange(curr: String) = _uiState.update { it.copy(currency = curr) }
    fun onBudgetChange(amount: String) = _uiState.update { it.copy(budgetAmount = amount) }
    fun onBudgetLevelChange(level: String) = _uiState.update { it.copy(budgetLevel = level) }

    fun previousStep() = _uiState.update { it.copy(step = (it.step - 1).coerceAtLeast(1), error = null) }

    fun nextStep() {
        val step = _uiState.value.step
        if (step in 1..3 && validateStep(step)) _uiState.update { it.copy(step = step + 1, error = null) }
    }

    private fun validateStep(step: Int): Boolean {
        val state = _uiState.value
        val error = when (step) {
            1 -> when {
                state.tripName.isBlank() -> "Vui lòng nhập tên chuyến đi."
                state.destination.isBlank() -> "Vui lòng chọn địa điểm đến."
                state.isResolvingDestination -> "Đang xác định địa điểm, vui lòng chờ."
                state.destinationId.isBlank() -> "Hãy chọn một địa điểm từ danh sách gợi ý."
                else -> null
            }
            2 -> {
                val format = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
                val start = runCatching { format.parse(state.startDate)?.takeIf { format.format(it) == state.startDate } }.getOrNull()
                val end = runCatching { format.parse(state.endDate)?.takeIf { format.format(it) == state.endDate } }.getOrNull()
                when {
                    start == null || end == null -> "Vui lòng chọn ngày bắt đầu và ngày kết thúc hợp lệ."
                    end <= start -> "Ngày kết thúc phải sau ngày bắt đầu."
                    else -> null
                }
            }
            3 -> state.budgetAmount.toDoubleOrNull().let { amount ->
                if (amount == null || !amount.isFinite() || amount < 0) "Ngân sách phải là số hợp lệ, không âm." else null
            }
            else -> null
        }
        if (error != null) _uiState.update { it.copy(step = step, error = error) }
        return error == null
    }

    fun getDestinationById(id: String) {
        viewModelScope.launch {
            val result = destinationRepository.getDestinationById(id).first {
                it is NetworkResult.Success || it is NetworkResult.Error
            }
            if (result is NetworkResult.Success) {
                selectDestination(result.data)
            }
        }
    }

    fun createTrip() {
        if (_uiState.value.isLoading || _uiState.value.isSuccess) return
        if ((1..3).any { !validateStep(it) }) return
        if (selectionJob?.isActive == true) {
            _uiState.update { it.copy(error = "Đang xác định địa điểm, vui lòng chờ.") }
            return
        }
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val user = authRepository.getCurrentUser()
            if (user == null) {
                _uiState.update { it.copy(isLoading = false, error = "Bạn cần đăng nhập để tạo chuyến đi.") }
                return@launch
            }
            val state = _uiState.value
            
            if (state.tripName.isEmpty() || state.destination.isEmpty() || state.startDate.isEmpty() || state.endDate.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, error = "Vui lòng điền đầy đủ các thông tin có dấu *") }
                return@launch
            }

            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
            val startDateLong: Long
            val endDateLong: Long
            try {
                startDateLong = sdf.parse(state.startDate)!!.time
                endDateLong = sdf.parse(state.endDate)!!.time
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "Định dạng ngày không hợp lệ") }
                return@launch
            }

            if (endDateLong <= startDateLong) {
                _uiState.update { it.copy(isLoading = false, error = "Ngày kết thúc phải sau ngày bắt đầu") }
                return@launch
            }

            val itinerary = mutableListOf<ItineraryDay>()
            try {
                val startCal = Calendar.getInstance()
                startCal.timeInMillis = startDateLong
                
                for (i in 1..state.durationDays) {
                    itinerary.add(ItineraryDay(
                        dayNumber = i,
                        date = startCal.timeInMillis,
                        activities = emptyList()
                    ))
                    startCal.add(Calendar.DAY_OF_MONTH, 1)
                }
            } catch (e: Exception) {}

            val newTrip = Trip(
                userId = user.uid,
                name = state.tripName.trim(),
                destination = state.destination,
                destinationId = state.destinationId,
                destinationProvince = selectedPlace?.province.orEmpty(),
                destinationLatitude = selectedPlace?.latitude,
                destinationLongitude = selectedPlace?.longitude,
                description = state.description.trim(),
                startDate = startDateLong,
                endDate = endDateLong,
                durationDays = state.durationDays,
                budgetAmount = state.budgetAmount.toDoubleOrNull() ?: 0.0,
                budgetLevel = state.budgetLevel,
                currency = state.currency,
                coverImageUrl = state.coverImageUrl,
                itinerary = itinerary,
                createdAt = System.currentTimeMillis()
            )

            tripRepository.createTrip(newTrip).collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true, error = null) }
                    is NetworkResult.Success -> _uiState.update { it.copy(isLoading = false, isSuccess = true, createdTripId = result.data) }
                    is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
            }
        }
    }
}
