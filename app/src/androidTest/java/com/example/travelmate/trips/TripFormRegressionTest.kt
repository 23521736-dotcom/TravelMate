package com.example.travelmate.trips

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.ui.viewmodel.ActivityPlaceViewModel
import com.example.travelmate.ui.viewmodel.PlanTripViewModel
import com.example.travelmate.util.NetworkResult
import java.lang.reflect.Proxy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Test

/** Local repositories keep validation and cancellation tests independent of live services. */
class TripFormRegressionTest {
    private val device get() = InstrumentationRegistry.getInstrumentation()
    private inline fun <reified T> fake(crossinline call: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> call(method.name) } as T

    @Test fun wizardValidatesBeforeAdvancingAndRetainsStep() {
        val destinations = fake<DestinationRepository> { method ->
            when (method) {
                "getSavedOfflineDestinations" -> flowOf(NetworkResult.Success(listOf(Destination(id = "local", name = "Hanoi"))))
                else -> error("Unexpected call: $method")
            }
        }
        val repository = fake<TripRepository> { error("Validation must not write a trip") }
        val auth = fake<AuthRepository> { error("Validation must not request an account") }
        val search = fake<PlaceSearchRepository> { flowOf(NetworkResult.Success(emptyList<Destination>())) }
        lateinit var model: PlanTripViewModel
        device.runOnMainSync {
            model = PlanTripViewModel(repository, auth, destinations, search)
            model.nextStep()
            assertEquals(1, model.uiState.value.step)
            assertNotNull(model.uiState.value.error)
            model.onTripNameChange("QA")
            model.selectDestination(Destination(id = "local", name = "Hanoi"))
            model.nextStep()
            assertEquals(2, model.uiState.value.step)
            model.onDatesChange("31/02/2026", "04/03/2026")
            model.nextStep()
            assertEquals(2, model.uiState.value.step)
            model.onDatesChange("20/12/2026", "22/12/2026")
            model.nextStep()
            assertEquals(3, model.uiState.value.step)
            model.onBudgetChange("NaN")
            model.nextStep()
            assertEquals(3, model.uiState.value.step)
            model.onBudgetChange("100")
            model.nextStep()
            assertEquals(4, model.uiState.value.step)
            model.previousStep()
            assertEquals("100", model.uiState.value.budgetAmount)
            model.viewModelScope.cancel()
        }
    }

    @Test fun closingPlaceLookupClearsBusyAndPreventsLateResult() {
        val repository = object : MapPlaceRepository {
            override val available = true
            override suspend fun autocomplete(query: String) = emptyList<Destination>()
            override suspend fun detail(id: String): Destination { awaitCancellation() }
            override suspend fun locate(id: String): Destination { awaitCancellation() }
            override suspend fun forward(address: String): List<Destination> { awaitCancellation() }
            override suspend fun reverse(point: GeoPoint) = emptyList<Destination>()
            override suspend fun searchInArea(query: String, area: PlaceSearchArea, origin: GeoPoint) = emptyList<PlaceSuggestion>()
        }
        device.runOnMainSync {
            val model = ActivityPlaceViewModel(repository)
            model.open(Trip(destination = "Hanoi"), null, null)
            assertTrue(model.uiState.value.busy)
            model.close()
            assertFalse(model.uiState.value.busy)
            assertNull(model.uiState.value.selected)
            model.viewModelScope.cancel()
        }
    }
}
