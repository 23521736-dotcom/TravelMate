package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Expense
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

data class AddExpenseUiState(val isLoading: Boolean = false, val isSuccess: Boolean = false,
    val error: String? = null, val editingExpense: Expense? = null)

@HiltViewModel
class AddExpenseViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    private val state = MutableStateFlow(AddExpenseUiState())
    val uiState = state.asStateFlow()
    private val draftId = UUID.randomUUID().toString()

    fun loadExpense(id: String, tripId: String?) {
        if (state.value.editingExpense?.id == id || state.value.isLoading) return
        state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val uid = authRepository.getCurrentUser()?.uid ?: error("Bạn cần đăng nhập lại.")
                val source = if (tripId.isNullOrBlank() || tripId == "global") tripRepository.getAllExpenses(uid) else tripRepository.getTripExpenses(tripId)
                when (val result = source.first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> state.update { it.copy(editingExpense = result.data.find { row -> row.id == id } ?: error("Khoản chi không còn tồn tại.")) }
                    is NetworkResult.Error -> error(result.message)
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Không tải được khoản chi.") } }
            finally { state.update { it.copy(isLoading = false) } }
        }
    }

    fun addExpense(tripId: String?, amount: String, currency: String, category: String, description: String, dateStr: String, expenseId: String? = null) {
        if (state.value.isLoading || state.value.isSuccess) return
        val value = amount.trim().replace(',', '.').toDoubleOrNull()
        val date = runCatching { SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }.let { f -> f.parse(dateStr)?.takeIf { f.format(it) == dateStr } } }.getOrNull()
        val validation = when {
            value == null || !value.isFinite() || value <= 0 -> "Nhập số tiền hợp lệ lớn hơn 0."
            !currency.matches(Regex("[A-Z]{3}")) -> "Đơn vị tiền không hợp lệ."
            category.isBlank() -> "Vui lòng chọn hạng mục."
            date == null -> "Ngày chi tiêu không hợp lệ."
            expenseId != null && state.value.editingExpense?.id != expenseId -> "Chưa tải được khoản chi để chỉnh sửa."
            else -> null
        }
        if (validation != null) { state.update { it.copy(error = validation) }; return }
        state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val uid = authRepository.getCurrentUser()?.uid ?: error("Bạn cần đăng nhập lại.")
                val previous = state.value.editingExpense
                val expense = (previous ?: Expense(id = draftId, userId = uid, tripId = tripId ?: "global")).copy(
                    amount = value!!, currency = currency, category = category, description = description.trim(), date = date!!.time)
                val operation = if (previous == null) tripRepository.addExpense(expense) else tripRepository.updateExpense(expense)
                when (val result = operation.first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> state.update { it.copy(isSuccess = true) }
                    is NetworkResult.Error -> error(result.message)
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Không lưu được khoản chi.") } }
            finally { state.update { it.copy(isLoading = false) } }
        }
    }

    fun deleteExpense() {
        val expense = state.value.editingExpense ?: return
        if (state.value.isLoading) return
        state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                when (val result = tripRepository.deleteExpense(expense.id).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> state.update { it.copy(isSuccess = true) }
                    is NetworkResult.Error -> error(result.message)
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Không xóa được khoản chi.") } }
            finally { state.update { it.copy(isLoading = false) } }
        }
    }
}
