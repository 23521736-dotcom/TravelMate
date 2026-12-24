package com.example.travelmate.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.data.local.ReviewDao
import com.example.travelmate.data.local.SyncStatus
import com.example.travelmate.data.model.toEntity
import com.example.travelmate.domain.model.Review
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.util.ImageCompressor
import com.example.travelmate.util.NetworkResult
import com.example.travelmate.worker.OfflineSyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

data class ReviewUiState(
    val reviews: List<Review> = emptyList(),
    val editingReview: Review? = null,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val savedPending: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val reviewRepository: ReviewRepository,
    private val authRepository: AuthRepository,
    private val destinationRepository: DestinationRepository,
    private val reviewDao: ReviewDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val draftId = UUID.randomUUID().toString()
    fun loadReview(id: String) {
        if (_uiState.value.editingReview?.id == id || _uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val user = authRepository.getCurrentUser() ?: error("Bạn cần đăng nhập lại.")
                val result = reviewRepository.getUserReviews(user.uid).first { it !is NetworkResult.Loading }
                if (result is NetworkResult.Success) _uiState.update { it.copy(editingReview = result.data.find { row -> row.id == id } ?: error("Đánh giá không còn tồn tại.")) }
                else error((result as? NetworkResult.Error)?.message ?: "Chưa tải được đánh giá.")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(error = e.message ?: "Chưa tải được đánh giá.") } }
            finally { _uiState.update { it.copy(isLoading = false) } }
        }
    }

    fun getReviews(destinationId: String) {
        viewModelScope.launch {
            reviewRepository.getReviewsForDestination(destinationId).collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> _uiState.update { it.copy(isLoading = false, reviews = result.data) }
                    is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
            }
        }
    }

    fun submitReviewWithUris(
        context: Context,
        destinationId: String,
        rating: Float,
        comment: String,
        imageUris: List<Uri>
    ) {
        if (_uiState.value.isLoading) return
        if (!rating.isFinite() || rating !in 1f..5f || imageUris.distinct().size + _uiState.value.editingReview?.imageUrls.orEmpty().size > 10) {
            _uiState.update { it.copy(error = "Chọn điểm từ 1 đến 5 và tối đa 10 ảnh.") }
            return
        }
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val staged = mutableListOf<java.io.File>()
            var accepted = false
            try {
                val user = authRepository.getCurrentUser() ?: error("Bạn cần đăng nhập lại để viết đánh giá.")
                val previous = _uiState.value.editingReview
                val id = previous?.id ?: draftId
                val existing = withContext(Dispatchers.IO) { reviewDao.getReview(id) }
                check(existing == null || existing.syncStatus == SyncStatus.SYNCED) {
                    "Đánh giá đang chờ xử lý. Kiểm tra Trạng thái đồng bộ trước khi sửa tiếp."
                }
                val result = destinationRepository.getDestinationById(destinationId).first { it !is NetworkResult.Loading }
                val destination = (result as? NetworkResult.Success)?.data ?: error("Không tìm thấy địa điểm.")
                for (uri in imageUris.distinct()) {
                    val bytes = ImageCompressor.compressImageUri(context, uri, maxDimension = 1024, quality = 80)
                        ?: error("Không thể đọc một trong các ảnh. Hãy chọn lại ảnh đó.")
                    staged += ImageCompressor.saveToInternalStorage(context, bytes, UUID.randomUUID().toString() + ".jpg")
                        ?: error("Không thể lưu ảnh tạm để đồng bộ.")
                }
                check(authRepository.getCurrentUser()?.uid == user.uid) { "Phiên đăng nhập đã thay đổi." }
                val review = Review(
                    id = id, destinationId = destinationId, userId = user.uid,
                    userName = user.fullName ?: "Traveler", userPhotoUrl = user.photoUrl,
                    rating = rating, comment = comment, imageUrls = previous?.imageUrls.orEmpty(),
                    destinationName = destination.name, destinationImage = destination.coverImage.orEmpty(),
                    createdAt = previous?.createdAt ?: System.currentTimeMillis()
                )
                withContext(Dispatchers.IO) {
                    reviewDao.insertReview(review.toEntity(SyncStatus.PENDING_CREATE, staged.map { Uri.fromFile(it).toString() }))
                    accepted = true
                }
                OfflineSyncScheduler.enqueue(context)
                _uiState.update { it.copy(isSuccess = true, savedPending = true) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.message ?: "Không lưu được đánh giá.") }
            } finally {
                if (!accepted) withContext(kotlinx.coroutines.NonCancellable) {
                    staged.forEach { ImageCompressor.deleteInternalFile(it) }
                }
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun resetState() {
        _uiState.update { ReviewUiState() }
    }
}
