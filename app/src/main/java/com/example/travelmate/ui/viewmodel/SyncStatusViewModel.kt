package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.repository.SyncOverview
import com.example.travelmate.domain.repository.SyncStatusRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SyncStatusState(val data: SyncOverview? = null, val error: String? = null, val busy: Boolean = false, val requested: Boolean = false)
@HiltViewModel
class SyncStatusViewModel @Inject constructor(private val repository: SyncStatusRepository) : ViewModel() {
    private val state = MutableStateFlow(SyncStatusState())
    val uiState = state.asStateFlow()
    fun refresh() {
        if (state.value.busy) return
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try { val overview = repository.overview(); state.update { it.copy(data = overview, error = null) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Chưa đọc được trạng thái đồng bộ.") } }
            finally { state.update { it.copy(busy = false) } }
        }
    }
    fun retry() { repository.retry(); state.update { it.copy(requested = true) }; refresh() }

    fun discardConflict(item: com.example.travelmate.domain.repository.PendingSyncItem) {
        viewModelScope.launch {
            try {
                repository.discardConflict(item)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state.update { it.copy(error = error.message ?: "Chưa bỏ được bản chờ.") }
            }
        }
    }
}
