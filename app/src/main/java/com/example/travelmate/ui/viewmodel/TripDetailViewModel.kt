package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import java.util.UUID
import javax.inject.Inject

data class TripDetailUiState(
    val trip: Trip? = null,
    val members: List<TripMember> = emptyList(),
    val currentUserMember: TripMember? = null,
    val expenses: List<Expense> = emptyList(),
    val totalSpent: Double = 0.0,
    val logs: List<TripLog> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val notificationRepository: NotificationRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TripDetailUiState())
    val uiState: StateFlow<TripDetailUiState> = _uiState.asStateFlow()

    private var tripJob: Job? = null
    private var membersJob: Job? = null
    private var expensesJob: Job? = null
    private var logsJob: Job? = null
    private var observedTripId: String? = null
    private val pendingBudgetWarnings = mutableSetOf<String>()

    fun getTrip(id: String, forceRefresh: Boolean = false) {
        if (id == observedTripId && tripJob?.isActive == true && !forceRefresh) return
        tripJob?.cancel()
        membersJob?.cancel()
        expensesJob?.cancel()
        logsJob?.cancel()
        membersJob = null
        expensesJob = null
        logsJob = null
        val sameTrip = observedTripId == id
        observedTripId = id
        _uiState.update {
            if (sameTrip) it.copy(isLoading = it.trip == null, error = null, currentUserMember = null)
            else TripDetailUiState(isLoading = true)
        }
        if (id.isBlank() || '/' in id) {
            _uiState.update { it.copy(isLoading = false, error = "Mã chuyến đi không hợp lệ.") }
            return
        }
        tripJob = viewModelScope.launch {
            tripRepository.getTripById(id).catch {
                _uiState.update { it.copy(isLoading = false, error = "Chưa tải được chuyến đi. Vui lòng thử lại.") }
            }.collect { result ->
                when (result) {
                    is NetworkResult.Loading -> {
                        if (_uiState.value.trip == null) {
                            _uiState.update { it.copy(isLoading = true) }
                        }
                    }
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(isLoading = false, trip = result.data, error = null,
                            totalSpent = tripBudgetSummary(result.data, it.expenses).spentInBudgetCurrency) }
                        if (membersJob?.isActive != true) fetchMembers(id)
                        if (expensesJob?.isActive != true) fetchExpenses(id)
                        if (logsJob?.isActive != true) fetchLogs(id)
                        checkBudgetThreshold()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = result.message) }
                    }
                }
            }
        }
    }

    private fun fetchMembers(tripId: String) {
        membersJob = viewModelScope.launch {
            val currentUser = authRepository.getCurrentUser()
            tripRepository.getTripMembers(tripId).catch {
                _uiState.update { it.copy(currentUserMember = null, error = "Chưa kiểm tra được quyền trong chuyến đi.") }
            }.collect { result ->
                when (result) {
                    is NetworkResult.Success -> {
                        val currentMember = result.data.find {
                            it.userId == currentUser?.uid && it.status == TripMember.STATUS_JOINED
                        }
                        _uiState.update { it.copy(members = result.data, currentUserMember = currentMember) }
                    }
                    is NetworkResult.Error -> _uiState.update { it.copy(currentUserMember = null, error = result.message) }
                    is NetworkResult.Loading -> Unit
                }
            }
        }
    }

    private fun fetchExpenses(tripId: String) {
        expensesJob = viewModelScope.launch {
            tripRepository.getTripExpenses(tripId).catch {
                _uiState.update { it.copy(error = "Chưa tải được chi tiêu của chuyến đi.") }
            }.collect { result ->
                if (result is NetworkResult.Success) {
                    _uiState.update { it.copy(expenses = result.data,
                        totalSpent = tripBudgetSummary(it.trip, result.data).spentInBudgetCurrency) }
                    checkBudgetThreshold()
                } else if (result is NetworkResult.Error) {
                    _uiState.update { it.copy(error = result.message) }
                }
            }
        }
    }

    private fun fetchLogs(tripId: String) {
        logsJob = viewModelScope.launch {
            tripRepository.getTripLogs(tripId).catch {
                _uiState.update { it.copy(error = "Chưa tải được lịch sử chuyến đi.") }
            }.collect { result ->
                if (result is NetworkResult.Success) {
                    _uiState.update { it.copy(logs = result.data) }
                }
            }
        }
    }

    private suspend fun cleanupImage(tripId: String, url: String?) {
        if (url.isNullOrBlank()) return
        try { kotlinx.coroutines.withTimeout(25_000) { tripRepository.cleanupTripImage(tripId, url) } }
        catch (e: kotlinx.coroutines.TimeoutCancellationException) { _uiState.update { it.copy(error = "Đã lưu thay đổi; ảnh cũ còn chờ dọn. Mở Thư viện ảnh để thử lại.") } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { _uiState.update { it.copy(error = "Đã lưu thay đổi; chưa dọn xong ảnh cũ. Có thể thử lại trong Thư viện ảnh.") } }
    }

    private fun logAction(action: String, details: String) {
        val tripId = _uiState.value.trip?.id ?: return
        viewModelScope.launch {
            val user = authRepository.getCurrentUser() ?: return@launch
            val log = TripLog(
                tripId = tripId,
                userId = user.uid,
                userName = user.fullName ?: user.displayName ?: "Traveler",
                action = action,
                details = details
            )
            tripRepository.addTripLog(log).collect { }
        }
    }

    private fun checkBudgetThreshold() {
        val snapshot = _uiState.value
        val trip = snapshot.trip ?: return
        if (tripBudgetSummary(trip, snapshot.expenses).warningThreshold == null) return
        viewModelScope.launch {
            val uid = authRepository.getCurrentUser()?.uid
            if (_uiState.value.trip != trip) return@launch
            val notification = tripBudgetWarning(trip, snapshot.expenses, uid) ?: return@launch
            if (!pendingBudgetWarnings.add(notification.id)) return@launch
            try {
                notificationRepository.addNotificationIfAbsent(notification)
            } catch (cancelled: CancellationException) {
                pendingBudgetWarnings.remove(notification.id)
                throw cancelled
            } catch (error: Exception) {
                pendingBudgetWarnings.remove(notification.id)
                android.util.Log.w("TripDetailVM", "Unable to save budget reminder", error)
            }
        }
    }

    fun saveActivity(dayIndex: Int, activity: TripActivity, imageBytes: ByteArray? = null) {
        val trip = _uiState.value.trip ?: return
        if (_uiState.value.isSaving) return
        val oldImage = trip.itinerary.getOrNull(dayIndex)?.activities?.find { it.id == activity.id }?.imageUrl
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                var finalActivity = activity
                if (imageBytes != null) {
                    val path = "trips/${trip.id}/activities/${UUID.randomUUID()}.jpg"
                    when (val upload = tripRepository.uploadImage(path, imageBytes).first { it !is NetworkResult.Loading }) {
                        is NetworkResult.Success -> finalActivity = activity.copy(imageUrl = upload.data)
                        is NetworkResult.Error -> { _uiState.update { it.copy(error = upload.message) }; return@launch }
                        else -> return@launch
                    }
                }
                val result = (if (activity.id.isEmpty()) tripRepository.addActivity(trip.id, dayIndex, finalActivity)
                    else tripRepository.updateActivity(trip.id, dayIndex, finalActivity)).first { it !is NetworkResult.Loading }
                when (result) {
                    is NetworkResult.Success -> {
                        if (imageBytes != null && oldImage != finalActivity.imageUrl) cleanupImage(trip.id, oldImage)
                        logAction(if (activity.id.isEmpty()) TripLog.ACTION_ADD_ACTIVITY else TripLog.ACTION_EDIT_ACTIVITY, activity.title)
                    }
                    is NetworkResult.Error -> _uiState.update { it.copy(error = result.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(error = e.message ?: "Chưa lưu được hoạt động.") } }
            finally { _uiState.update { it.copy(isSaving = false) } }
        }
    }

    fun deleteActivity(dayIndex: Int, activityId: String) {
        val trip = _uiState.value.trip ?: return
        val activity = trip.itinerary.getOrNull(dayIndex)?.activities?.find { it.id == activityId }
        viewModelScope.launch {
            tripRepository.deleteActivity(trip.id, dayIndex, activityId).collect { result ->
                if (result is NetworkResult.Success) {
                    logAction(TripLog.ACTION_DELETE_ACTIVITY, activity?.title ?: "Unknown")
                    cleanupImage(trip.id, activity?.imageUrl)
                    getTrip(trip.id)
                } else if (result is NetworkResult.Error) _uiState.update { it.copy(error = result.message) }
            }
        }
    }

    fun toggleActivityDone(dayIndex: Int, activityId: String) {
        val tripId = _uiState.value.trip?.id ?: return
        viewModelScope.launch {
            tripRepository.toggleActivityDone(tripId, dayIndex, activityId).collect { result ->
                if (result is NetworkResult.Success) getTrip(tripId)
                else if (result is NetworkResult.Error) _uiState.update { it.copy(error = result.message) }
            }
        }
    }

    fun deleteExpense(expenseId: String) {
        val expense = _uiState.value.expenses.find { it.id == expenseId }
        viewModelScope.launch {
            tripRepository.deleteExpense(expenseId).collect { result ->
                if (result is NetworkResult.Success) {
                    logAction(TripLog.ACTION_DELETE_EXPENSE, expense?.description ?: "Unknown")
                } else if (result is NetworkResult.Error) _uiState.update { it.copy(error = result.message) }
            }
        }
    }

    fun updateTripCover(imageBytes: ByteArray) {
        val trip = _uiState.value.trip ?: return
        if (_uiState.value.isSaving) return
        val oldImage = trip.coverImageUrl
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                val path = "trips/${trip.id}/cover_${UUID.randomUUID()}.jpg"
                when (val upload = tripRepository.uploadImage(path, imageBytes).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> {
                        when (val saved = tripRepository.updateTripCover(trip.id, oldImage, upload.data).first { it !is NetworkResult.Loading }) {
                            is NetworkResult.Success -> {
                                logAction(TripLog.ACTION_UPDATE_TRIP, "Đã cập nhật ảnh bìa")
                                cleanupImage(trip.id, oldImage)
                            }
                            is NetworkResult.Error -> {
                                cleanupImage(trip.id, upload.data)
                                _uiState.update { it.copy(error = saved.message) }
                            }
                            else -> Unit
                        }
                    }
                    is NetworkResult.Error -> _uiState.update { it.copy(error = upload.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(error = e.message ?: "Chưa đổi được ảnh bìa.") } }
            finally { _uiState.update { it.copy(isSaving = false) } }
        }
    }

    fun updateTrip(before: Trip, after: Trip, onSuccess: (SaveReceipt) -> Unit) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                when (val result = tripRepository.updateTrip(before, after).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> onSuccess(result.data)
                    is NetworkResult.Error -> _uiState.update { it.copy(error = result.message) }
                    else -> Unit
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(error = e.message ?: "Chưa lưu được chuyến đi.") } }
            finally { _uiState.update { it.copy(isSaving = false) } }
        }
    }

    fun canEdit(): Boolean = _uiState.value.currentUserMember?.role.let { it == TripMember.ROLE_OWNER || it == TripMember.ROLE_EDITOR }
    fun isOwner(): Boolean = _uiState.value.currentUserMember?.role == TripMember.ROLE_OWNER

    fun updateMemberRole(userId: String, role: String) {
        val tripId = _uiState.value.trip?.id ?: return
        val member = _uiState.value.members.find { it.userId == userId }
        val tripName = _uiState.value.trip?.name ?: "Chuyến đi"
        
        viewModelScope.launch {
            tripRepository.updateMemberRole(tripId, userId, role).collect { result ->
                if (result is NetworkResult.Success) {
                    logAction(TripLog.ACTION_CHANGE_ROLE, "Thay đổi vai trò ${member?.userName} thành $role")
                    
                    // Send notification to the affected user
                    val notification = Notification(
                        userId = userId,
                        title = "Thay đổi vai trò!",
                        message = "Bạn đã được cập nhật thành $role trong chuyến đi '$tripName'.",
                        type = "role_change",
                        tripId = tripId
                    )
                    notificationRepository.addNotification(notification).collect { }
                }
            }
        }
    }

    fun transferOwnership(newOwnerId: String) {
        val tripId = _uiState.value.trip?.id ?: return
        val currentOwnerId = _uiState.value.currentUserMember?.userId ?: return
        val newOwner = _uiState.value.members.find { it.userId == newOwnerId }
        val tripName = _uiState.value.trip?.name ?: "Chuyến đi"

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            tripRepository.transferOwnership(tripId, currentOwnerId, newOwnerId).collect { result ->
                if (result is NetworkResult.Success) {
                    logAction(TripLog.ACTION_CHANGE_ROLE, "Chuyển quyền trưởng nhóm cho ${newOwner?.userName}")
                    
                    // Notify new owner
                    val notification = Notification(
                        userId = newOwnerId,
                        title = "Bạn là trưởng nhóm mới!",
                        message = "Bạn đã được chuyển quyền trưởng nhóm cho chuyến đi '$tripName'.",
                        type = "role_change",
                        tripId = tripId
                    )
                    notificationRepository.addNotification(notification).collect { }

                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    fun removeMember(userId: String) {
        val tripId = _uiState.value.trip?.id ?: return
        val member = _uiState.value.members.find { it.userId == userId }
        viewModelScope.launch {
            tripRepository.removeMember(tripId, userId).collect { result ->
                if (result is NetworkResult.Success) {
                    logAction(TripLog.ACTION_CHANGE_ROLE, "Đã xóa ${member?.userName} khỏi nhóm")
                }
            }
        }
    }

    fun leaveTrip(onSuccess: () -> Unit) {
        val tripId = _uiState.value.trip?.id ?: return
        val userId = _uiState.value.currentUserMember?.userId ?: return
        viewModelScope.launch {
            tripRepository.leaveTrip(tripId, userId).collect { result ->
                if (result is NetworkResult.Success) {
                    logAction(TripLog.ACTION_LEAVE_TRIP, "Thành viên đã rời nhóm")
                    onSuccess()
                }
            }
        }
    }

    fun deleteTrip(id: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            tripRepository.deleteTrip(id).collect { result ->
                if (result is NetworkResult.Success) onSuccess()
                else if (result is NetworkResult.Error) _uiState.update { it.copy(error = result.message) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        tripJob?.cancel()
        membersJob?.cancel()
        expensesJob?.cancel()
        logsJob?.cancel()
    }
}
