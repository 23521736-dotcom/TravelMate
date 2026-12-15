package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Destination
import com.example.travelmate.domain.model.HotelDetails
import com.example.travelmate.domain.model.HotelRateQuote
import com.example.travelmate.domain.model.HotelRateSearch
import com.example.travelmate.domain.model.HotelReview
import com.example.travelmate.domain.model.HotelSearchQuery
import com.example.travelmate.domain.model.HotelSummary
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.domain.repository.HotelRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HotelStayUiState(
    val trip: Trip? = null,
    val locationLabel: String = "",
    val hotels: List<HotelSummary> = emptyList(),
    val hotelDetails: HotelDetails? = null,
    val reviews: List<HotelReview> = emptyList(),
    val rates: List<HotelRateQuote> = emptyList(),
    val isSearching: Boolean = false,
    val isLoadingDetails: Boolean = false,
    val isLoadingRates: Boolean = false,
    val error: String? = null,
    val detailError: String? = null,
    val ratesError: String? = null
)

@HiltViewModel
class HotelStayViewModel @Inject constructor(
    private val hotelRepository: HotelRepository,
    private val tripRepository: TripRepository,
    private val destinationRepository: DestinationRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(HotelStayUiState())
    val uiState: StateFlow<HotelStayUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var activeSearch: Pair<String, Int>? = null
    private var activeHotel: Pair<String, String>? = null

    fun searchForTrip(tripId: String, radiusKm: Int = 3) {
        val normalizedRadius = radiusKm.coerceIn(1, 50)
        val searchKey = tripId to normalizedRadius
        if (searchJob?.isActive == true && activeSearch == searchKey) return
        searchJob?.cancel()
        activeSearch = searchKey
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, error = null, hotels = emptyList()) }
            try {
                val trip = loadTrip(tripId)
                val destination = loadDestination(trip.destinationId)
                val query = makeSearchQuery(trip, destination, normalizedRadius)
                _uiState.update {
                    it.copy(trip = trip, locationLabel = destination?.name ?: trip.destination)
                }
                hotelRepository.search(query).collect { result ->
                    when (result) {
                        is NetworkResult.Loading -> _uiState.update { it.copy(isSearching = true) }
                        is NetworkResult.Success -> _uiState.update {
                            it.copy(hotels = result.data, isSearching = false, error = null)
                        }
                        is NetworkResult.Error -> _uiState.update {
                            it.copy(isSearching = false, error = result.message)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(isSearching = false, error = error.message ?: "Không thể tìm chỗ ở.")
                }
            }
        }
    }

    fun loadHotel(tripId: String, hotelId: String) {
        val hotelKey = tripId to hotelId
        if (detailJob?.isActive == true && activeHotel == hotelKey) return
        detailJob?.cancel()
        activeHotel = hotelKey
        detailJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingDetails = true,
                    isLoadingRates = true,
                    hotelDetails = null,
                    reviews = emptyList(),
                    rates = emptyList(),
                    detailError = null,
                    ratesError = null
                )
            }
            try {
                val tripDeferred = async { loadTrip(tripId) }
                val detailsDeferred = async { hotelRepository.getDetails(hotelId).terminalResult() }
                val reviewsDeferred = async { hotelRepository.getReviews(hotelId, "vi").terminalResult() }
                val trip = tripDeferred.await()
                val detailResult = detailsDeferred.await()
                val reviewsResult = reviewsDeferred.await()
                _uiState.update { state ->
                    state.copy(
                        trip = trip,
                        hotelDetails = (detailResult as? NetworkResult.Success)?.data,
                        detailError = (detailResult as? NetworkResult.Error)?.message,
                        isLoadingDetails = false,
                        reviews = (reviewsResult as? NetworkResult.Success)?.data.orEmpty()
                    )
                }
                loadRates(trip, hotelId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(isLoadingDetails = false, isLoadingRates = false, detailError = error.message)
                }
            }
        }
    }

    private suspend fun loadRates(trip: Trip, hotelId: String) {
        if (trip.startDate <= 0L || trip.endDate <= trip.startDate) {
            _uiState.update { it.copy(isLoadingRates = false, ratesError = "Chuyến đi chưa có ngày hợp lệ để kiểm tra giá.") }
            return
        }
        val checkIn = Instant.ofEpochMilli(trip.startDate).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val checkOut = Instant.ofEpochMilli(trip.endDate).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val currency = trip.currency.uppercase().takeIf { it.matches(Regex("^[A-Z]{3}$")) } ?: "USD"
        val request = HotelRateSearch(
            hotelIds = listOf(hotelId),
            checkIn = checkIn,
            checkOut = checkOut,
            currency = currency,
            guestNationality = "VN",
            occupancies = listOf(com.example.travelmate.domain.model.HotelOccupancy(adults = 2)),
            sessionId = UUID.randomUUID().toString()
        )
        hotelRepository.getRates(request).collect { result ->
            when (result) {
                is NetworkResult.Loading -> _uiState.update { it.copy(isLoadingRates = true) }
                is NetworkResult.Success -> _uiState.update {
                    it.copy(rates = result.data, isLoadingRates = false, ratesError = null)
                }
                is NetworkResult.Error -> _uiState.update {
                    it.copy(isLoadingRates = false, ratesError = result.message)
                }
            }
        }
    }

    private suspend fun loadTrip(tripId: String): Trip =
        (tripRepository.getTripById(tripId).first {
            it is NetworkResult.Success || it is NetworkResult.Error
        } as? NetworkResult.Success)?.data ?: error("Không tải được thông tin chuyến đi.")

    private suspend fun loadDestination(destinationId: String): Destination? {
        if (destinationId.isBlank()) return null
        return (destinationRepository.getDestinationById(destinationId).first {
            it is NetworkResult.Success || it is NetworkResult.Error
        } as? NetworkResult.Success)?.data
    }

    private fun makeSearchQuery(trip: Trip, destination: Destination?, radiusKm: Int): HotelSearchQuery {
        val latitude = destination?.latitude
        val longitude = destination?.longitude
        if (latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            (latitude != 0.0 || longitude != 0.0)
        ) {
            return HotelSearchQuery.Nearby(latitude, longitude, radiusKm.coerceIn(1, 50), 50)
        }

        val city = destination?.name?.takeIf(String::isNotBlank) ?: trip.destination
        require(city.isNotBlank()) { "Chuyến đi chưa có địa điểm để tìm khách sạn." }
        val countryCode = resolveCountryCode(destination?.country.orEmpty())
        require(countryCode != null) { "Không xác định được quốc gia của địa điểm này." }
        return HotelSearchQuery.City(city, countryCode, 50)
    }

    private fun resolveCountryCode(country: String): String? {
        val normalized = country.trim().lowercase(Locale.ROOT)
        if (normalized.matches(Regex("^[a-z]{2}$"))) return normalized.uppercase(Locale.ROOT)
        if (normalized.isBlank()) return "VN"
        return COUNTRY_CODE_BY_NAME[normalized]
    }

    private suspend fun <T> kotlinx.coroutines.flow.Flow<NetworkResult<T>>.terminalResult(): NetworkResult<T> =
        first { it is NetworkResult.Success || it is NetworkResult.Error }

    private companion object {
        val COUNTRY_CODE_BY_NAME: Map<String, String> by lazy {
            Locale.getISOCountries().flatMap { code ->
                listOf(
                    Locale("", code).getDisplayCountry(Locale.ENGLISH),
                    Locale("vi", code).getDisplayCountry(Locale("vi"))
                ).map { it.lowercase(Locale.ROOT) to code }
            }.toMap()
        }
    }
}
