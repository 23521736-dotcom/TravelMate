package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.RoutingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ItineraryLeg(val fromId: String, val toId: String, val route: MapRoute? = null, val error: String? = null)
data class ItineraryMapState(val day: Int = -1, val legs: List<ItineraryLeg> = emptyList(), val busy: Boolean = false, val progress: String = "", val error: String? = null)

@HiltViewModel
class ItineraryMapViewModel @Inject constructor(private val routing: RoutingRepository) : ViewModel() {
    private val state = MutableStateFlow(ItineraryMapState())
    val uiState = state.asStateFlow()
    private var trip: Trip? = null
    private var job: Job? = null
    private var generation = 0
    fun open(value: Trip, day: Int) { generation++; job?.cancel(); trip = value; state.value = ItineraryMapState(day = day) }
    fun chooseDay(day: Int) { generation++; job?.cancel(); state.value = ItineraryMapState(day = day) }
    fun stop() { generation++; job?.cancel(); state.update { it.copy(busy = false, progress = "") } }
    fun calculate() {
        if (state.value.busy) return
        val activities = trip?.itinerary?.getOrNull(state.value.day)?.activities ?: return
        val pairs = itineraryPairs(activities)
        if (pairs.isEmpty()) { state.update { it.copy(error = "Cần hai hoạt động liên tiếp có vị trí.") }; return }
        if (pairs.size > 30) { state.update { it.copy(error = "Mỗi lần tính tối đa 30 chặng. Hãy chia lịch trình thành các ngày nhỏ hơn.") }; return }
        val token = ++generation
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, legs = emptyList(), error = null) }
            try {
                pairs.forEachIndexed { index, (from, to) ->
                    state.update { it.copy(progress = "Đang tính chặng ${index + 1}/${pairs.size}") }
                    val leg = try {
                        val origin = from.mapPoint()!!; val destination = to.mapPoint()!!
                        ItineraryLeg(from.id, to.id, if (origin == destination) MapRoute("", TravelEstimate(0.0, 0.0)) else routing.direction(origin, destination))
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { ItineraryLeg(from.id, to.id, error = mapErrorMessage(e)) }
                    currentCoroutineContext().ensureActive()
                    state.update { it.copy(legs = it.legs + leg) }
                }
            } finally { if (token == generation) state.update { it.copy(busy = false, progress = "") } }
        }
    }
}
