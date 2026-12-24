package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class HotelStayUiState(
    val trip: Trip? = null, val locationLabel: String = "", val center: GeoPoint? = null,
    val hotels: List<HotelSummary> = emptyList(), val hotelDetails: HotelDetails? = null,
    val reviews: List<HotelReview> = emptyList(), val rates: List<HotelRateQuote> = emptyList(),
    val listRates: Map<String, HotelRateQuote> = emptyMap(), val criteria: StaySearchCriteria? = null,
    val isSearching: Boolean = false, val isLoadingMore: Boolean = false, val hasMore: Boolean = false,
    val isLoadingDetails: Boolean = false, val isLoadingRates: Boolean = false, val isLoadingReviews: Boolean = false,
    val error: String? = null, val detailError: String? = null, val ratesError: String? = null, val reviewsError: String? = null,
    val ratesUpdatedAt: Long? = null
)

@HiltViewModel
class HotelStayViewModel @Inject constructor(
    private val hotelRepository: HotelRepository,
    private val tripRepository: TripRepository,
    private val destinationRepository: DestinationRepository,
    private val session: HotelSearchSession
) : ViewModel() {
    private val state = MutableStateFlow(HotelStayUiState())
    val uiState = state.asStateFlow()
    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var rateJob: Job? = null
    private var query: HotelSearchQuery? = null
    private var nextOffset = 0
    private var searchGeneration = 0
    private var rateGeneration = 0

    fun applyCriteria(value: StaySearchCriteria) {
        try {
            value.rateSearch(listOf("validation"))
            state.value.trip?.id?.let { session.put(it, value) }
            rateGeneration++; rateJob?.cancel()
            state.update { it.copy(criteria = value, rates = emptyList(), listRates = emptyMap(), ratesError = null, ratesUpdatedAt = null, isLoadingRates = false, error = null) }
        } catch (e: Exception) { state.update { it.copy(error = e.message ?: "Điều kiện tìm kiếm không hợp lệ.") } }
    }

    fun chooseCenter(place: Destination, radiusKm: Int) {
        try {
            val center = GeoPoint(place.latitude, place.longitude)
            state.update { it.copy(center = center, locationLabel = place.name) }
            searchPage(HotelSearchQuery.Nearby(center.latitude, center.longitude, radiusKm, 20), false, false)
        } catch (e: Exception) { state.update { it.copy(error = e.message) } }
    }

    fun searchForTrip(tripId: String, radiusKm: Int = 3, forceRefresh: Boolean = false) {
        if (!forceRefresh && state.value.trip?.id == tripId && state.value.error == null && query != null &&
            ((query as? HotelSearchQuery.Nearby)?.radiusKm ?: radiusKm) == radiusKm) return
        val token = ++searchGeneration
        searchJob?.cancel(); rateGeneration++; rateJob?.cancel()
        searchJob = viewModelScope.launch {
            state.update { it.copy(isSearching = true, error = null, hotels = emptyList(), listRates = emptyMap(), hasMore = false, isLoadingRates = false) }
            try {
                val trip = loadTrip(tripId)
                val criteria = session.get(tripId) ?: StaySearchCriteria(date(trip.startDate), date(trip.endDate), currency = trip.currency)
                var point = state.value.center?.takeIf { state.value.trip?.id == tripId }
                    ?: point(trip.destinationLatitude, trip.destinationLongitude)
                if (point == null && trip.destinationId.isNotBlank()) {
                    val destination = destinationRepository.getDestinationById(trip.destinationId).terminal()
                    if (destination is NetworkResult.Success) point = point(destination.data.latitude, destination.data.longitude)
                }
                state.update { it.copy(trip = trip, criteria = criteria, center = point,
                    locationLabel = if (it.trip?.id == tripId && it.center != null) it.locationLabel else trip.destination) }
                val request = point?.let { HotelSearchQuery.Nearby(it.latitude, it.longitude, radiusKm, 20) }
                    ?: HotelSearchQuery.City(trip.destinationProvince.ifBlank { trip.destination }, "VN", 20)
                query = request
                consumePage(request, false, forceRefresh, token)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (token == searchGeneration) state.update { it.copy(isSearching = false, error = e.message ?: "Không tải được chỗ ở.") } }
        }
    }

    fun loadMore() {
        val current = query ?: return
        if (!state.value.hasMore || state.value.isLoadingMore || state.value.isSearching) return
        val next = when (current) { is HotelSearchQuery.Nearby -> current.copy(offset = nextOffset); is HotelSearchQuery.City -> current.copy(offset = nextOffset) }
        searchPage(next, true, false)
    }

    private fun searchPage(value: HotelSearchQuery, append: Boolean, force: Boolean) {
        val token = ++searchGeneration
        searchJob?.cancel()
        if (!append) { rateGeneration++; rateJob?.cancel(); query = value }
        searchJob = viewModelScope.launch { consumePage(value, append, force, token) }
    }

    private suspend fun consumePage(value: HotelSearchQuery, append: Boolean, force: Boolean, token: Int) {
        state.update { it.copy(isSearching = !append, isLoadingMore = append, error = null,
            hotels = if (append) it.hotels else emptyList(), listRates = if (append) it.listRates else emptyMap(), isLoadingRates = if (append) it.isLoadingRates else false,
            ratesError = if (append) it.ratesError else null, ratesUpdatedAt = if (append) it.ratesUpdatedAt else null) }
        when (val result = hotelRepository.search(value, force).terminal()) {
            is NetworkResult.Success -> if (token == searchGeneration) {
                nextOffset = result.data.nextOffset
                state.update { it.copy(hotels = ((if (append) it.hotels else emptyList()) + result.data.items).distinctBy { hotel -> hotel.id },
                    isSearching = false, isLoadingMore = false, hasMore = result.data.hasMore) }
            }
            is NetworkResult.Error -> if (token == searchGeneration) state.update { it.copy(isSearching = false, isLoadingMore = false, error = result.message) }
            else -> Unit
        }
    }

    fun checkVisibleRates(ids: List<String>) {
        val criteria = state.value.criteria ?: return
        val token = ++rateGeneration
        rateJob?.cancel()
        rateJob = viewModelScope.launch {
            state.update { it.copy(isLoadingRates = true, ratesError = null) }
            try {
                val request = criteria.rateSearch(ids.distinct().take(20))
                when (val result = hotelRepository.getRates(request).terminal()) {
                    is NetworkResult.Success -> if (token == rateGeneration) state.update { it.copy(listRates = it.listRates.filterKeys { id -> id !in request.hotelIds } + result.data.filter { rate -> rate.totalPrice != null && rate.currency == criteria.currency }.groupBy { rate -> rate.hotelId }.mapValues { (_, rates) -> rates.minBy { rate -> rate.totalPrice!! } }, ratesUpdatedAt = System.currentTimeMillis()) }
                    is NetworkResult.Error -> state.update { it.copy(ratesError = result.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(ratesError = e.message) } }
            finally { if (token == rateGeneration) state.update { it.copy(isLoadingRates = false) } }
        }
    }

    fun loadHotel(tripId: String, hotelId: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            state.update { it.copy(isLoadingDetails = true, isLoadingRates = true, isLoadingReviews = true, hotelDetails = null, rates = emptyList(), reviews = emptyList(), detailError = null, ratesError = null, reviewsError = null) }
            try {
                val trip = loadTrip(tripId)
                val criteria = session.get(tripId) ?: StaySearchCriteria(date(trip.startDate), date(trip.endDate), currency = trip.currency)
                state.update { it.copy(trip = trip, criteria = criteria) }
                supervisorScope {
                    launch {
                        when (val result = hotelRepository.getDetails(hotelId).terminal()) {
                            is NetworkResult.Success -> state.update { it.copy(hotelDetails = result.data, isLoadingDetails = false) }
                            is NetworkResult.Error -> state.update { it.copy(detailError = result.message, isLoadingDetails = false) }
                            else -> Unit
                        }
                    }
                    launch {
                        when (val result = hotelRepository.getReviews(hotelId, "vi").terminal()) {
                            is NetworkResult.Success -> state.update { it.copy(reviews = result.data, isLoadingReviews = false) }
                            is NetworkResult.Error -> state.update { it.copy(reviewsError = result.message, isLoadingReviews = false) }
                            else -> Unit
                        }
                    }
                    launch {
                        try {
                            when (val result = hotelRepository.getRates(criteria.rateSearch(listOf(hotelId))).terminal()) {
                                is NetworkResult.Success -> state.update { it.copy(rates = result.data, ratesUpdatedAt = System.currentTimeMillis()) }
                                is NetworkResult.Error -> state.update { it.copy(ratesError = result.message) }
                                else -> Unit
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { state.update { it.copy(ratesError = e.message) } }
                        finally { state.update { it.copy(isLoadingRates = false) } }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(isLoadingDetails = false, isLoadingReviews = false, isLoadingRates = false, detailError = e.message) } }
        }
    }

    private suspend fun loadTrip(id: String): Trip = when (val result = tripRepository.getTripById(id).terminal()) {
        is NetworkResult.Success -> result.data
        is NetworkResult.Error -> error(result.message)
        else -> error("Không tải được chuyến đi.")
    }
    private suspend fun <T> Flow<NetworkResult<T>>.terminal() = first { it !is NetworkResult.Loading }
    private fun date(value: Long) = Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    private fun point(lat: Double?, lng: Double?) = if (lat == null || lng == null || (lat == 0.0 && lng == 0.0)) null else runCatching { GeoPoint(lat, lng) }.getOrNull()
}
