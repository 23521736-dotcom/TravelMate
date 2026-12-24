package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class TripOptimizationState(
    val busy: Boolean = false,
    val loadingLabel: String? = null,
    val saving: Boolean = false,
    val resolved: List<TripActivity> = emptyList(),
    val preview: List<TripActivity> = emptyList(),
    val estimate: TravelEstimate? = null,
    val error: String? = null,
    val saved: Boolean = false
)

@HiltViewModel
class TripOptimizationViewModel @Inject constructor(
    private val places: MapPlaceRepository,
    private val routing: RoutingRepository,
    private val trips: TripRepository
) : ViewModel() {
    private val state = MutableStateFlow(TripOptimizationState())
    val uiState = state.asStateFlow()
    private var job: Job? = null
    private var trip: Trip? = null
    private var dayIndex = 0
    private var operation = 0
    fun open(value: Trip, day: Int) {
        operation++
        job?.cancel(); trip = value.copy(itinerary = value.itinerary.toList()); dayIndex = day
        state.value = TripOptimizationState()
    }
    fun close() { operation++; job?.cancel(); state.value = TripOptimizationState() }
    private fun execute(label: String, saving: Boolean = false, block: suspend () -> Unit) {
        if (job?.isActive == true) return
        val token = ++operation
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, loadingLabel = label, saving = saving, error = null) }
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (token == operation) state.update { it.copy(error = mapErrorMessage(e)) } }
            finally { if (token == operation) state.update { it.copy(busy = false, loadingLabel = null, saving = false) } }
        }
    }
    fun resolveAddresses() = execute("Đang xác định vị trí các hoạt động…") {
        state.update { it.copy(resolved = emptyList(), preview = emptyList(), estimate = null) }
        val source = trip?.itinerary?.getOrNull(dayIndex)?.activities ?: error("Không có lịch trình.")
        require(TripOptimizationPolicy.supports(source.size)) { "Cần từ 3 đến 10 hoạt động để tối ưu lộ trình." }
        val resolved = source.map { activity ->
            if (activity.latitude != null && activity.longitude != null) {
                GeoPoint(activity.latitude!!, activity.longitude!!); activity
            } else {
                require(activity.location.isNotBlank()) { "Hoạt động ${activity.title} chưa có địa chỉ." }
                val candidates = places.forward(activity.location)
                require(candidates.size == 1) { "${activity.title}: chưa có vị trí chính xác. Mở chỉnh sửa và chọn địa điểm trước khi tối ưu." }
                val place = candidates.single()
                activity.copy(latitude = place.latitude, longitude = place.longitude)
            }
        }
        state.update { it.copy(resolved = resolved) }
    }
    fun optimize() = execute("Đang tính phương án di chuyển…") {
        state.update { it.copy(preview = emptyList(), estimate = null) }
        val resolved = state.value.resolved
        require(TripOptimizationPolicy.supports(resolved.size)) { "Cần xác nhận vị trí cho 3–10 hoạt động trước." }
        val optimized = routing.optimize(resolved.map { GeoPoint(it.latitude!!, it.longitude!!) })
        val preview = optimized.originalIndices.map { resolved[it] }
        val fixedChanged = resolved.indices.any { index -> resolved[index].timeFixed && resolved[index].time.isNotBlank() && optimized.originalIndices[index] != index }
        require(!fixedChanged) { "Phương án làm đổi vị trí hoạt động có giờ cố định. Giữ lịch trình hiện tại; hãy điều chỉnh giờ trước khi tối ưu." }
        state.update { it.copy(preview = preview, estimate = optimized.route.estimate) }
    }
    fun save() = execute("Đang lưu lịch trình…", saving = true) {
        val original = trip ?: error("Không có chuyến đi.")
        val preview = state.value.preview
        require(TripOptimizationPolicy.supports(preview.size) && preview.size == original.itinerary.getOrNull(dayIndex)?.activities?.size) { "Chưa có phương án hợp lệ để lưu." }
        val expected = original.itinerary.getOrNull(dayIndex) ?: error("Ngày không tồn tại.")
        val result = trips.applyOptimizedDay(original.id, dayIndex, expected, preview).first { it !is NetworkResult.Loading }
        if (result is NetworkResult.Error) error(result.message)
        state.update { it.copy(saved = true) }
    }
}
