package com.example.travelmate.trips

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import com.example.travelmate.MainActivity
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.ui.screen.AddExpenseScreen
import com.example.travelmate.ui.theme.TravelMateTheme
import com.example.travelmate.ui.viewmodel.*
import com.example.travelmate.util.NetworkResult
import java.lang.reflect.Proxy
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExpenseAmountUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T> fake(crossinline body: (String, Array<out Any?>?) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> body(method.name, args) } as T

    @Test fun amountFieldAcceptsDecimalSeparatorAndSavesExactDollarAmount() {
        var saved: Expense? = null
        val trips = fake<TripRepository> { method, args ->
            check(method == "addExpense"); saved = args!![0] as Expense; flowOf(NetworkResult.Success(Unit))
        }
        val auth = fake<AuthRepository> { method, _ -> check(method == "getCurrentUser"); User(uid = "qa") }
        val notifications = fake<NotificationRepository> { method, _ -> error("Unexpected notification $method") }
        lateinit var model: AddExpenseViewModel
        lateinit var details: TripDetailViewModel
        rule.runOnUiThread {
            model = AddExpenseViewModel(trips, auth)
            details = TripDetailViewModel(trips, notifications, auth)
            rule.activity.setContent { TravelMateTheme { AddExpenseScreen(null, onBackClick = {}, onSaveClick = {}, viewModel = model, tripDetailViewModel = details) } }
        }
        try {
            rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("12.50")
            rule.onAllNodes(hasSetTextAction())[0].assertTextContains("12.50")
            rule.onNodeWithText("USD").performClick()
            rule.onNodeWithText("Lưu").performScrollTo().performClick()
            rule.waitUntil(5_000) { saved != null }
            rule.runOnIdle { assertEquals(12.5, saved!!.amount, .0001); assertEquals("USD", saved!!.currency) }
        } finally { rule.runOnUiThread { model.viewModelScope.cancel(); details.viewModelScope.cancel() } }
    }
}
