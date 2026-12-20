package com.example.travelmate.trips

import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.ui.viewmodel.TripDetailUiState
import com.example.travelmate.ui.viewmodel.TripDetailViewModel
import com.example.travelmate.util.NetworkResult
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Uses local flows; never changes the signed-in account or live trip documents. */
@RunWith(AndroidJUnit4::class)
class TripDetailRecoveryTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private inline fun <reified T> fake(crossinline call: (String, Array<out Any?>?) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            call(method.name, args)
        } as T

    private fun create(
        trip: (String) -> Flow<NetworkResult<Trip>>,
        members: Flow<NetworkResult<List<TripMember>>> = flowOf(NetworkResult.Success(emptyList())),
        expenses: (String) -> Flow<NetworkResult<List<Expense>>> = { flowOf(NetworkResult.Success(emptyList())) }
    ): TripDetailViewModel {
        val repository = fake<TripRepository> { method, args ->
            when (method) {
                "getTripById" -> trip(args!![0] as String)
                "getTripMembers" -> members
                "getTripExpenses" -> expenses(args!![0] as String)
                "getTripLogs" -> flowOf(NetworkResult.Success(emptyList<TripLog>()))
                else -> error("Unexpected trip call: $method")
            }
        }
        val auth = fake<AuthRepository> { method, _ ->
            check(method == "getCurrentUser")
            User(uid = "local-test-user")
        }
        val notifications = fake<NotificationRepository> { method, _ -> error("Unexpected notification write: $method") }
        lateinit var model: TripDetailViewModel
        instrumentation.runOnMainSync { model = TripDetailViewModel(repository, notifications, auth) }
        return model
    }

    private fun await(model: TripDetailViewModel, predicate: (TripDetailUiState) -> Boolean) = runBlocking {
        withTimeout(5_000) { model.uiState.first(predicate) }
    }

    private fun close(model: TripDetailViewModel) = instrumentation.runOnMainSync { model.viewModelScope.cancel() }

    @Test fun failedActiveListenerCanBeRestartedAndRecover() {
        val calls = AtomicInteger()
        val stream = MutableStateFlow<NetworkResult<Trip>>(NetworkResult.Loading)
        val model = create(trip = { calls.incrementAndGet(); stream })
        try {
            instrumentation.runOnMainSync { model.getTrip("trip") }
            stream.value = NetworkResult.Error("Permission denied")
            await(model) { it.error == "Permission denied" && !it.isLoading }
            instrumentation.runOnMainSync { model.getTrip("trip", forceRefresh = true) }
            assertEquals(2, calls.get())
            stream.value = NetworkResult.Success(Trip(id = "trip"))
            await(model) { it.trip?.id == "trip" && !it.isLoading && it.error == null }
        } finally { close(model) }
    }

    @Test fun thrownReadFailureStopsLoadingWithoutCrashing() {
        val model = create(trip = { flow { throw IllegalStateException("Read failed") } })
        try {
            instrumentation.runOnMainSync { model.getTrip("trip") }
            await(model) { it.error != null && !it.isLoading }
            assertNull(model.uiState.value.trip)
        } finally { close(model) }
    }

    @Test fun changingTripClearsOldExpensesAndCancelsPreviousListener() {
        val first = MutableStateFlow<NetworkResult<Trip>>(NetworkResult.Success(Trip(id = "first")))
        val second = MutableStateFlow<NetworkResult<Trip>>(NetworkResult.Loading)
        val model = create(trip = { if (it == "first") first else second }, expenses = { id ->
            flowOf(NetworkResult.Success(if (id == "first") listOf(Expense(amount = 100.0)) else emptyList()))
        })
        try {
            instrumentation.runOnMainSync { model.getTrip("first") }
            await(model) { it.expenses.isNotEmpty() }
            instrumentation.runOnMainSync { model.getTrip("second") }
            assertNull(model.uiState.value.trip)
            assertTrue(model.uiState.value.expenses.isEmpty())
            first.value = NetworkResult.Success(Trip(id = "first", name = "Late update"))
            second.value = NetworkResult.Success(Trip(id = "second"))
            await(model) { it.trip?.id == "second" && !it.isLoading }
            assertTrue(model.uiState.value.expenses.isEmpty())
        } finally { close(model) }
    }

    @Test fun membershipFailureRevokesPreviouslyLoadedEditPermission() {
        val members = MutableStateFlow<NetworkResult<List<TripMember>>>(NetworkResult.Success(listOf(
            TripMember(userId = "local-test-user", role = TripMember.ROLE_OWNER)
        )))
        val model = create(trip = { flowOf(NetworkResult.Success(Trip(id = "trip"))) }, members = members)
        try {
            instrumentation.runOnMainSync { model.getTrip("trip") }
            await(model) { it.currentUserMember?.role == TripMember.ROLE_OWNER }
            members.value = NetworkResult.Error("Permission denied")
            await(model) { it.currentUserMember == null && it.error == "Permission denied" }
        } finally { close(model) }
    }
}
