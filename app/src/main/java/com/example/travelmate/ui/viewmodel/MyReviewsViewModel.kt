package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Review
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import javax.inject.Inject

data class MyReviewsUiState(
    val reviews: List<Review> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val isDeleteSuccess: Boolean = false
)

@HiltViewModel
class MyReviewsViewModel @Inject constructor(
    private val reviewRepository: ReviewRepository,
    private val authRepository: AuthRepository,
    private val reviewDao: com.example.travelmate.data.local.ReviewDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyReviewsUiState())
    val uiState: StateFlow<MyReviewsUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private var deleting = false

    init {
        loadMyReviews()
    }

    fun loadMyReviews() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val user = authRepository.getCurrentUser() ?: return@launch
            reviewRepository.getUserReviews(user.uid).catch { error -> _uiState.update { it.copy(isLoading = false, error = error.message ?: "Chưa tải được đánh giá.") } }.collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> _uiState.update { it.copy(isLoading = false, reviews = result.data, error = null) }
                    is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
            }
        }
    }

    fun deleteReview(review: Review) {
        if (deleting) return
        deleting = true
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
            when (val result = withTimeout(40_000) { reviewRepository.deleteReview(review.destinationId, review.id).first { it !is NetworkResult.Loading } }) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> {
                        // Keep any pending upload journal until the worker has read the deletion marker.
                        withContext(Dispatchers.IO) { reviewDao.deleteSyncedReview(review.id) }
                        _uiState.update { it.copy(isLoading = false, isDeleteSuccess = true) }
                        // Review list will be updated automatically via the listener in getUserReviews
                    }
                    is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
            }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) { _uiState.update { it.copy(error = "Chưa xác nhận xóa xong. Hãy tải lại trước khi thử tiếp.") } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(error = e.message ?: "Chưa xóa được đánh giá.") } }
            finally { deleting = false; _uiState.update { it.copy(isLoading = false) } }
        }
    }

    fun resetDeleteState() {
        _uiState.update { it.copy(isDeleteSuccess = false) }
    }
}
