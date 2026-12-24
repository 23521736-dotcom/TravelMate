package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Notification
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class NotificationUiState(
    val notifications: List<Notification> = emptyList(), val selectedNotification: Notification? = null,
    val isDetailLoading: Boolean = false, val detailError: String? = null, val isLoading: Boolean = false,
    val error: String? = null, val more: Boolean = false, val loadingMore: Boolean = false, val busy: Boolean = false
)

@HiltViewModel
class NotificationViewModel @Inject constructor(private val repository: NotificationRepository, private val auth: AuthRepository) : ViewModel() {
    private val state = MutableStateFlow(NotificationUiState())
    val uiState = state.asStateFlow()
    private var detailJob: Job? = null
    private var listJob: Job? = null
    private var windowSize = 40
    init { refresh() }

    fun refresh() = observeWindow(loadingMore = false)

    private fun observeWindow(loadingMore: Boolean) {
        listJob?.cancel()
        val limit = windowSize
        state.update { it.copy(loadingMore = loadingMore, error = null) }
        listJob = viewModelScope.launch {
            val user = auth.getCurrentUser()
            if (user == null) {
                state.update { it.copy(isLoading = false, loadingMore = false, notifications = emptyList(), error = "Bạn cần đăng nhập lại.") }
                return@launch
            }
            val updates = if (limit == 40) repository.getUserNotifications(user.uid)
                else repository.observeNotificationWindow(user.uid, limit)
            updates.catch {
                state.update { it.copy(isLoading = false, loadingMore = false, error = "Chưa tải được thông báo.") }
            }.collect { result ->
                when (result) {
                    is NetworkResult.Loading -> state.update { it.copy(isLoading = it.notifications.isEmpty()) }
                    is NetworkResult.Success -> state.update {
                        it.copy(notifications = result.data, isLoading = false, loadingMore = false, error = null, more = result.data.size >= limit)
                    }
                    is NetworkResult.Error -> state.update { it.copy(isLoading = false, loadingMore = false, error = result.message) }
                }
            }
        }
    }

    fun loadMore() {
        if (!state.value.more || state.value.loadingMore) return
        windowSize += 40
        observeWindow(loadingMore = true)
    }

    fun markAsRead(id: String) { viewModelScope.launch {
        val user = auth.getCurrentUser() ?: return@launch
        when (val result = repository.markAsRead(user.uid, id).first { it !is NetworkResult.Loading }) {
            is NetworkResult.Success -> {
                state.update { it.copy(notifications = it.notifications.map { row -> if (row.id == id) row.copy(read = true) else row }) }
            }
            is NetworkResult.Error -> state.update { it.copy(error = result.message) }
            else -> Unit
        }
    } }
    fun markAllAsRead() = operation {
        val user = auth.getCurrentUser() ?: error("Bạn cần đăng nhập lại.")
        val result = repository.markAllAsRead(user.uid).first { it !is NetworkResult.Loading }
        if (result is NetworkResult.Error) error(result.message)
        state.update { it.copy(notifications = it.notifications.map { row -> row.copy(read = true) }) }
    }
    fun delete(ids: List<String>) = operation {
        val user = auth.getCurrentUser() ?: error("Bạn cần đăng nhập lại.")
        repository.delete(user.uid, ids)
        state.update { it.copy(notifications = it.notifications.filterNot { row -> row.id in ids }) }
    }
    private fun operation(block: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Chưa thực hiện được thao tác thông báo.") } }
            finally { state.update { it.copy(busy = false) } }
        }
    }
    fun fetchNotificationDetail(id: String) {
        detailJob?.cancel()
        state.update { it.copy(isDetailLoading = true, selectedNotification = null, detailError = null) }
        detailJob = viewModelScope.launch {
            try {
                val user = auth.getCurrentUser() ?: error("Bạn cần đăng nhập lại.")
                val notice = repository.getNotification(user.uid, id)
                state.update { it.copy(selectedNotification = notice, isDetailLoading = false, detailError = if (notice == null) "Thông báo không còn tồn tại." else null) }
                if (notice != null && !notice.isRead) markAsRead(id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(isDetailLoading = false, detailError = e.message ?: "Chưa tải được thông báo.") } }
        }
    }
}
