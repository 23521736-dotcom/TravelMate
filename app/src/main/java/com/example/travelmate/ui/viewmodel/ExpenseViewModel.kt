package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
import java.util.UUID
import javax.inject.Inject

data class ExpenseUiState(
    val isLoading: Boolean = false,
    val expenses: List<Expense> = emptyList(),
    val tripNames: Map<String, String> = emptyMap(),
    val month: String = YearMonth.now().toString(),
    val monthlyBudget: MonthlyBudget? = null,
    val budgetSaved: Int = 0,
    val isSavingBudget: Boolean = false,
    val error: String? = null
) {
    val currentMonthExpenses: List<Expense> get() = expenses.filter {
        YearMonth.from(Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault())).toString() == month
    }
    val monthlySummary get() = currencyBudgetSummary(monthlyBudget?.currency ?: "VND", monthlyBudget?.amount ?: 0.0, currentMonthExpenses)
}

@HiltViewModel
class ExpenseViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val authRepository: AuthRepository,
    private val budgetRepository: BudgetRepository,
    private val notificationRepository: NotificationRepository
) : ViewModel() {
    private val state = MutableStateFlow(ExpenseUiState())
    val uiState = state.asStateFlow()
    private var expensesJob: Job? = null
    private var budgetJob: Job? = null
    private var tripsJob: Job? = null
    private val reminders = mutableSetOf<String>()
    init { refreshData() }

    fun refreshData() {
        expensesJob?.cancel()
        tripsJob?.cancel()
        tripsJob = viewModelScope.launch {
            val uid = authRepository.getCurrentUser()?.uid ?: return@launch
            tripRepository.getUserTrips(uid).catch { /* Expense data remains usable without trip labels. */ }.collect { result ->
                if (result is NetworkResult.Success) state.update { it.copy(tripNames = result.data.associate { trip -> trip.id to trip.name }) }
            }
        }
        loadBudget()
        expensesJob = viewModelScope.launch {
            val uid = authRepository.getCurrentUser()?.uid ?: return@launch
            tripRepository.getAllExpenses(uid).catch {
                state.update { it.copy(isLoading = false, error = "Chưa tải được chi tiêu. Vui lòng thử lại.") }
            }.collect { result ->
                when (result) {
                    is NetworkResult.Loading -> state.update { it.copy(isLoading = it.expenses.isEmpty()) }
                    is NetworkResult.Error -> state.update { it.copy(isLoading = false, error = result.message) }
                    is NetworkResult.Success -> {
                        state.update { it.copy(expenses = result.data.sortedByDescending(Expense::date), isLoading = false, error = null) }
                        checkBudget()
                    }
                }
            }
        }
    }

    fun changeMonth(delta: Long) {
        state.update { it.copy(month = YearMonth.parse(it.month).plusMonths(delta).toString(), monthlyBudget = null) }
        loadBudget()
    }

    private fun loadBudget() {
        budgetJob?.cancel()
        val month = state.value.month
        budgetJob = viewModelScope.launch {
            val uid = authRepository.getCurrentUser()?.uid ?: return@launch
            try {
                when (val result = budgetRepository.getMonthlyBudget(uid, month).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> { state.update { it.copy(monthlyBudget = result.data) }; checkBudget() }
                    is NetworkResult.Error -> state.update { it.copy(error = result.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = "Chưa tải được ngân sách tháng.") } }
        }
    }

    private fun checkBudget() {
        val snapshot = state.value
        val budget = snapshot.monthlyBudget ?: return
        val summary = snapshot.monthlySummary
        if (budget.hasNotifiedThreshold || !summary.comparable || budget.amount <= 0 || !budget.amount.isFinite() || budget.thresholdPercent !in 1..100 ||
            summary.spentInBudgetCurrency < budget.amount * budget.thresholdPercent / 100) return
        val key = UUID.nameUUIDFromBytes("monthly:${budget.userId}:${snapshot.month}:${budget.currency}:${budget.amount}:${budget.thresholdPercent}".toByteArray()).toString()
        if (!reminders.add(key)) return
        viewModelScope.launch {
            try {
                notificationRepository.addNotificationIfAbsent(Notification(id = key, userId = budget.userId,
                    title = "Cảnh báo ngân sách tháng", message = "Bạn đã dùng ít nhất ${budget.thresholdPercent}% ngân sách ${budget.currency} tháng ${snapshot.month}.",
                    type = "monthly_budget", actionUrl = "expenses"))
                budgetRepository.updateNotificationFlag(budget.userId, snapshot.month, true).first { it !is NetworkResult.Loading }
            } catch (e: CancellationException) { reminders.remove(key); throw e }
            catch (e: Exception) { reminders.remove(key) }
        }
    }

    fun saveBudget(amount: Double, thresholdPercent: Int, currency: String = "VND") {
        if (state.value.isSavingBudget) return
        if (!amount.isFinite() || amount <= 0 || thresholdPercent !in 1..100 || !currency.matches(Regex("[A-Z]{3}"))) {
            state.update { it.copy(error = "Nhập ngân sách dương, đơn vị tiền hợp lệ và ngưỡng từ 1 đến 100%.") }; return
        }
        val month = state.value.month
        state.update { it.copy(isSavingBudget = true, error = null) }
        viewModelScope.launch {
            try {
                val uid = authRepository.getCurrentUser()?.uid ?: error("Bạn cần đăng nhập lại.")
                val budget = MonthlyBudget(userId = uid, month = month, amount = amount, thresholdPercent = thresholdPercent, currency = currency)
                when (val result = budgetRepository.saveMonthlyBudget(budget).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> {
                        state.update { it.copy(monthlyBudget = budget, budgetSaved = it.budgetSaved + 1) }
                        checkBudget()
                    }
                    is NetworkResult.Error -> state.update { it.copy(error = result.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Không lưu được ngân sách.") } }
            finally { state.update { it.copy(isSavingBudget = false) } }
        }
    }
    fun clearError() { state.update { it.copy(error = null) } }
}
