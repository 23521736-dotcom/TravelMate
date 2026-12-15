package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.repository.MapPlaceRepository
import com.example.travelmate.domain.repository.RoutingRepository
import com.example.travelmate.domain.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class MapToolsState(
    val origin: GeoPoint? = null,
    val originLabel: String = "Chọn điểm xuất phát bằng cách nhấn giữ bản đồ",
    val route: MapRoute? = null,
    val comparisons: List<Pair<String, TravelEstimate?>> = emptyList(),
    val staticImage: ByteArray? = null,
    val loading: Boolean = false,
    val loadingLabel: String? = null,
    val error: String? = null
)

@HiltViewModel
class MapToolsViewModel @Inject constructor(
    private val places: MapPlaceRepository,
    private val routing: RoutingRepository,
    private val deviceLocation: com.example.travelmate.domain.repository.DeviceLocationProvider
) : ViewModel() {
    private val state = MutableStateFlow(MapToolsState())
    val uiState = state.asStateFlow()
    private var job: Job? = null
    private var operation = 0
    fun reset() { operation++; job?.cancel(); state.value = MapToolsState() }
    fun useCurrentLocation() = run("Đang xác định vị trí hiện tại…") {
        val point = deviceLocation.current()
        state.update { it.copy(origin = point, originLabel = "Vị trí hiện tại (${point.asQuery()})", route = null, comparisons = emptyList(), staticImage = null) }
    }
    private fun run(label: String, block: suspend () -> Unit) {
        val token = ++operation
        job?.cancel()
        job = viewModelScope.launch {
            state.update { it.copy(loading = true, loadingLabel = label, error = null) }
            try { block() }
            catch (e: kotlinx.coroutines.TimeoutCancellationException) { if (token == operation) state.update { it.copy(error = "Không lấy được vị trí kịp thời. Hãy nhập địa chỉ hoặc chọn điểm trên bản đồ.") } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (token == operation) state.update { it.copy(error = mapErrorMessage(e)) } }
            finally { if (token == operation) state.update { it.copy(loading = false, loadingLabel = null) } }
        }
    }
    fun forward(address: String) = run("Đang tìm địa chỉ xuất phát…") {
        val place = places.forward(address).firstOrNull() ?: error("Không tìm thấy địa chỉ.")
        state.update { it.copy(origin = GeoPoint(place.latitude, place.longitude), originLabel = place.location, route = null, comparisons = emptyList(), staticImage = null) }
    }
    fun confirmOrigin(point: GeoPoint) = run("Đang xác định địa chỉ điểm đã chọn…") {
        val label = places.reverse(point).firstOrNull()?.location ?: point.asQuery()
        state.update { it.copy(origin = point, originLabel = label, route = null, comparisons = emptyList(), staticImage = null) }
    }
    fun routeTo(destination: GeoPoint) = run("Đang tìm đường đi…") {
        val origin = state.value.origin ?: error("Hãy chọn điểm xuất phát trước.")
        val route = routing.direction(origin, destination)
        state.update { it.copy(route = route) }
    }
    fun loadStaticRoute(destination: GeoPoint) = run("Đang tải ảnh tuyến đường…") {
        if (state.value.staticImage == null) {
            val origin = state.value.origin ?: error("Hãy chọn điểm xuất phát trước.")
            val image = routing.staticRoute(origin, destination)
            state.update { it.copy(staticImage = image) }
        }
    }
    fun compare(points: List<Pair<String, GeoPoint>>) = run("Đang so sánh thời gian di chuyển…") {
        val origin = state.value.origin ?: error("Hãy chọn điểm xuất phát trước.")
        val limited = points.take(10)
        val estimates = routing.matrix(origin, limited.map { it.second })
        state.update { it.copy(comparisons = limited.map { it.first }.zip(estimates).sortedBy { it.second?.seconds ?: Double.MAX_VALUE }) }
    }
}
