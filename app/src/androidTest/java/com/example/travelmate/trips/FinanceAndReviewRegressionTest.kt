package com.example.travelmate.trips

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.ui.viewmodel.AddExpenseViewModel
import com.example.travelmate.ui.viewmodel.ReviewViewModel
import com.example.travelmate.data.local.ReviewDao
import com.example.travelmate.util.NetworkResult
import java.lang.reflect.Proxy
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class FinanceAndReviewRegressionTest {
    private val device get() = InstrumentationRegistry.getInstrumentation()
    private inline fun <reified T> fake(crossinline call: (String, Array<out Any?>?) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> call(method.name, args) } as T
    private fun auth() = fake<AuthRepository> { method, _ -> check(method == "getCurrentUser"); User(uid = "owner") }

    @Test fun savingDollarsKeepsDecimalsAndDoesNotInventBudgetRestrictions() {
        var saved: Expense? = null
        val repository = fake<TripRepository> { method, args ->
            check(method == "addExpense"); saved = args!![0] as Expense; flowOf(NetworkResult.Loading, NetworkResult.Success(Unit))
        }
        lateinit var model: AddExpenseViewModel
        device.runOnMainSync { model = AddExpenseViewModel(repository, auth()); model.addExpense(null, "100,50", "USD", "Food", "QA", "20/12/2026") }
        try {
            runBlocking { withTimeout(5000) { model.uiState.first { it.isSuccess } } }
            assertEquals("USD", saved!!.currency); assertEquals(100.5, saved!!.amount, .001)
        } finally { device.runOnMainSync { model.viewModelScope.cancel() } }
    }
    @Test fun editingExpenseUpdatesOriginalIdAndOwner() {
        var saved: Expense? = null
        val original = Expense(id = "qa", userId = "owner", amount = 10.0, currency = "USD")
        val repository = fake<TripRepository> { method, args -> when (method) {
            "getAllExpenses" -> flowOf(NetworkResult.Loading, NetworkResult.Success(listOf(original)))
            "updateExpense" -> { saved = args!![0] as Expense; flowOf(NetworkResult.Success(Unit)) }
            else -> error("Unexpected call $method")
        } }
        lateinit var model: AddExpenseViewModel
        device.runOnMainSync { model = AddExpenseViewModel(repository, auth()); model.loadExpense("qa", null) }
        try {
            runBlocking { withTimeout(5000) { model.uiState.first { it.editingExpense != null } } }
            device.runOnMainSync { model.addExpense(null, "10.25", "USD", "Food", "Edited", "20/12/2026", "qa") }
            runBlocking { withTimeout(5000) { model.uiState.first { it.isSuccess } } }
            assertEquals("qa", saved!!.id); assertEquals("owner", saved!!.userId); assertEquals(10.25, saved!!.amount, .001)
        } finally { device.runOnMainSync { model.viewModelScope.cancel() } }
    }
    @Test fun invalidAmountNeverWritesAnExpense() {
        val repository = fake<TripRepository> { _, _ -> error("Must not write invalid amount") }
        device.runOnMainSync {
            val model = AddExpenseViewModel(repository, auth())
            model.addExpense(null, "NaN", "USD", "Food", "QA", "20/12/2026")
            assertNotNull(model.uiState.value.error); assertFalse(model.uiState.value.isLoading)
            model.viewModelScope.cancel()
        }
    }
    @Test fun reviewSubmissionWaitsPastLoadingAndKeepsStableRecord() {
        var saved: com.example.travelmate.data.local.ReviewEntity? = null
        val reviews = fake<ReviewRepository> { method, _ -> error("Unexpected foreground write: $method") }
        val places = fake<DestinationRepository> { method, _ -> check(method == "getDestinationById"); flowOf(NetworkResult.Loading, NetworkResult.Success(Destination(id = "qa", name = "QA place"))) }
        val dao = fake<ReviewDao> { method, args -> when (method) {
            "getReview" -> null
            "insertReview" -> { saved = args!![0] as com.example.travelmate.data.local.ReviewEntity; Unit }
            else -> error("Unexpected DAO call $method")
        } }
        lateinit var model: ReviewViewModel
        device.runOnMainSync { model = ReviewViewModel(reviews, auth(), places, dao); model.submitReviewWithUris(device.targetContext, "qa", 4f, "QA review", emptyList()) }
        try {
            val state = runBlocking { withTimeout(5000) { model.uiState.first { it.isSuccess || it.error != null } } }
            assertTrue(state.error, state.isSuccess); assertTrue(state.savedPending); assertEquals("QA place", saved!!.destinationName); assertEquals("owner", saved!!.userId)
        } finally { device.runOnMainSync { model.viewModelScope.cancel() } }
    }
}
