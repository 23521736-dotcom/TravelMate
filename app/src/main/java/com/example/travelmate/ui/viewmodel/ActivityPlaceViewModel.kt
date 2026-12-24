package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.MapPlaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ActivityPlaceState(
    val area: PlaceSearchArea? = null, val origin: GeoPoint? = null, val originLabel: String = "",
    val query: String = "", val results: List<PlaceSuggestion> = emptyList(),
    val selected: Destination? = null, val busy: Boolean = false, val error: String? = null
)

@HiltViewModel
class ActivityPlaceViewModel @Inject constructor(private val places: MapPlaceRepository) : ViewModel() {
    private val state = MutableStateFlow(ActivityPlaceState())
    val uiState = state.asStateFlow()
    private var job: Job? = null
    private var generation = 0
    private var previous: TripActivity? = null
    fun usePreceding(activity: TripActivity?) {
        previous = activity
        val area = state.value.area ?: return
        generation++
        job?.cancel()
        state.update { it.copy(origin = activity?.mapPoint() ?: area.center, originLabel = activity?.takeIf { it.mapPoint() != null }?.title ?: area.label,
            results = emptyList(), query = "", busy = false) }
    }

    fun open(trip: Trip, activity: TripActivity?, preceding: TripActivity?) {
        previous = preceding
        val existing = activity?.mapPoint()?.let { point -> Destination(id = activity.placeId.orEmpty(),
            name = activity.placeName ?: activity.location, location = activity.location,
            latitude = point.latitude, longitude = point.longitude, province = activity.province.orEmpty()) }
        state.value = ActivityPlaceState(selected = existing)
        run {
            val place = if (trip.destinationLatitude != null && trip.destinationLongitude != null && trip.destinationProvince.isNotBlank())
                Destination(name = trip.destination, province = trip.destinationProvince, latitude = trip.destinationLatitude!!, longitude = trip.destinationLongitude!!)
                else if (trip.destinationId.startsWith("goong_")) places.detail(trip.destinationId)
                else places.forward(trip.destination).firstOrNull() ?: error("Không tìm thấy điểm đến. Hãy chọn khu vực tìm kiếm.")
            applyArea(place)
        }
    }

    private suspend fun applyArea(place: Destination) {
        val point = GeoPoint(place.latitude, place.longitude)
        val province = place.province.ifBlank { places.reverse(point).firstOrNull()?.province.orEmpty() }
        require(province.isNotBlank()) { "Chưa xác định tỉnh/thành. Hãy chọn lại khu vực." }
        state.update { it.copy(area = PlaceSearchArea(province, point, place.name), origin = previous?.mapPoint() ?: point,
            originLabel = previous?.takeIf { it.mapPoint() != null }?.title ?: place.name, results = emptyList(), query = "") }
    }

    fun changeArea(address: String) = run {
        require(address.trim().length >= 3) { "Nhập tên tỉnh/thành hoặc địa điểm." }
        val place = places.forward(address.trim()).firstOrNull() ?: error("Không tìm thấy khu vực.")
        applyArea(place)
    }

    private fun run(block: suspend () -> Unit) {
        job?.cancel()
        val token = ++generation
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, error = null) }
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (generation == token) state.update { it.copy(error = mapErrorMessage(e)) } }
            finally { if (generation == token) state.update { it.copy(busy = false) } }
        }
    }

    fun search(query: String) {
        state.update { it.copy(query = query, results = emptyList()) }
        run {
            if (query.trim().length < 3) return@run
            delay(500)
            val snapshot = state.value
            val area = snapshot.area ?: error("Chọn khu vực tìm kiếm trước.")
            val results = places.searchInArea(query, area, snapshot.origin ?: area.center)
            currentCoroutineContext().ensureActive()
            state.update { it.copy(results = results) }
        }
    }

    fun select(suggestion: PlaceSuggestion) = run {
        val place = places.locate(suggestion.id)
        val province = place.province.ifBlank { suggestion.province }
        require(sameProvince(province, state.value.area?.province.orEmpty())) { "Địa điểm nằm ngoài khu vực tìm kiếm." }
        state.update { it.copy(selected = place.copy(name = suggestion.name, province = province), results = emptyList(), query = "") }
    }

    fun clearSelection() { generation++; job?.cancel(); state.update { it.copy(selected = null, busy = false) } }
    fun close() { generation++; job?.cancel(); state.update { it.copy(busy = false) } }
}
