package com.example.travelmate.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.travelmate.data.local.ExpenseDao
import com.example.travelmate.data.local.ReviewDao
import com.example.travelmate.data.local.ReviewEntity
import com.example.travelmate.data.local.SyncStatus
import com.example.travelmate.data.local.TripDao
import com.example.travelmate.data.model.toDomainModel
import com.example.travelmate.data.model.toEntity
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.Expense
import com.example.travelmate.data.model.TripEditConflict
import com.example.travelmate.data.remote.FirestoreTripWrites
import com.example.travelmate.data.remote.FirestoreExpenseWrites
import com.example.travelmate.data.remote.FirestoreAvatarWrites
import com.example.travelmate.data.remote.SupabaseService
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.io.File

@HiltWorker
class NetworkSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tripDao: TripDao,
    private val reviewDao: ReviewDao,
    private val expenseDao: ExpenseDao,
    private val tripWrites: FirestoreTripWrites,
    private val expenseWrites: FirestoreExpenseWrites,
    private val avatarWrites: FirestoreAvatarWrites,
    private val storage: SupabaseService,
    private val tripRepository: TripRepository,
    private val reviewRepository: ReviewRepository,
    private val authRepository: com.example.travelmate.domain.repository.AuthRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        android.util.Log.d("NetworkSyncWorker", "Starting offline sync...")
        var allSuccess = true

        try {
            val activeUser = authRepository.getCurrentUser()?.uid ?: return Result.success()

            // 1. Sync Trips
            val pendingTrips = tripDao.getPendingSyncTrips().filter { it.cachedForUserId == activeUser || (it.cachedForUserId.isBlank() && it.userId == activeUser) }
            for (tripEntity in pendingTrips) {
                if (authRepository.getCurrentUser()?.uid != activeUser) return Result.retry()
                try {
                    when (tripEntity.syncStatus) {
                        SyncStatus.PENDING_CREATE -> tripWrites.create(
                            tripEntity.toDomainModel(), activeUser,
                            tripEntity.mutationBase?.let { Json.decodeFromString(Trip.serializer(), it) }
                        )
                        SyncStatus.PENDING_UPDATE -> {
                            val base = tripEntity.mutationBase?.let { Json.decodeFromString(Trip.serializer(), it) }
                                ?: throw TripEditConflict("Bản sửa cũ không có dữ liệu đối chiếu.")
                            tripWrites.updateInfo(activeUser, base, tripEntity.toDomainModel())
                        }
                        SyncStatus.PENDING_DELETE -> tripRepository.deleteTripDataRemotely(tripEntity.id)
                        else -> continue
                    }
                    if (tripEntity.syncStatus == SyncStatus.PENDING_DELETE) {
                        tripDao.finishDeletion(tripEntity.id, tripEntity.mutationId)
                        expenseDao.deleteExpensesWithTrip(tripEntity.id)
                    } else {
                        val server = tripWrites.confirmedTrip(tripEntity.id).toEntity(SyncStatus.SYNCED, activeUser)
                        tripDao.confirmSavedTrip(tripEntity, server, Json.encodeToString(Trip.serializer(), tripEntity.toDomainModel()))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (error.hasEditConflict()) {
                        tripDao.finishMutation(tripEntity.id, tripEntity.mutationId, SyncStatus.CONFLICT)
                    } else {
                        allSuccess = false
                        android.util.Log.w("NetworkSyncWorker", "Trip write pending", error)
                    }
                }
            }

            // 2. Sync Reviews
            val pendingReviews = reviewDao.getPendingSyncReviews().filter { it.userId == activeUser }
            for (reviewEntity in pendingReviews) {
                if (authRepository.getCurrentUser()?.uid != activeUser) return Result.retry()
                if (reviewEntity.syncStatus == SyncStatus.PENDING_CREATE) {
                    if (reviewRepository.isReviewDeleted(activeUser, reviewEntity.id)) {
                        cleanupRemovedReview(reviewEntity)
                        continue
                    }
                    var uploadedUrls = reviewEntity.imageUrls.toMutableList()
                    var pendingUris = reviewEntity.localImageUris.toMutableList()
                    var uploadFailed = false

                    for (localUri in reviewEntity.localImageUris) {
                        try {
                            val uri = android.net.Uri.parse(localUri)
                            val bytes = applicationContext.contentResolver.openInputStream(uri)?.readBytes()
                            if (bytes == null) {
                                uploadFailed = true
                                break
                            }
                            val path = reviewUploadPath(reviewEntity, localUri)
                            val uploadResult = tripRepository.uploadImage(path, bytes).first { it !is NetworkResult.Loading }
                            if (uploadResult is NetworkResult.Success) {
                                uploadedUrls.add(uploadResult.data)
                                pendingUris.remove(localUri)
                                // Persist after every upload: retries never create duplicate image uploads.
                                reviewDao.updateUploadProgress(reviewEntity.id, uploadedUrls, pendingUris)
                                deleteLocalUri(localUri)
                            } else {
                                uploadFailed = true
                                break
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            uploadFailed = true
                            break
                        }
                    }

                    if (!uploadFailed) {
                        val finalReview = reviewEntity.toDomainModel().copy(imageUrls = uploadedUrls)
                        val result = reviewRepository.addReview(finalReview).first { it !is NetworkResult.Loading }
                        if (result is NetworkResult.Success) {
                            if (reviewRepository.isReviewDeleted(activeUser, reviewEntity.id)) {
                                cleanupRemovedReview(reviewDao.getReview(reviewEntity.id) ?: reviewEntity)
                            } else {
                                reviewDao.markSynced(reviewEntity.id, uploadedUrls)
                            }
                        } else if (result is NetworkResult.Error && result.exception?.hasEditConflict() == true) {
                            cleanupRemovedReview(reviewDao.getReview(reviewEntity.id) ?: reviewEntity)
                        } else {
                            allSuccess = false
                        }
                    } else {
                        allSuccess = false
                    }
                }
            }

            // 3. Sync Expenses
            val pendingExpenses = expenseDao.getPendingSyncExpenses().filter { (it.pendingActorUid.ifBlank { it.userId }) == activeUser }
            for (row in pendingExpenses) {
                if (row.syncStatus == SyncStatus.CONFLICT) continue
                if (authRepository.getCurrentUser()?.uid != activeUser) return Result.retry()
                try {
                    val draft = row.toDomainModel()
                    val baseline = row.mutationBase?.let { Json.decodeFromString(Expense.serializer(), it) }
                    expenseWrites.apply(draft, row.syncStatus, activeUser, baseline)
                    if (row.syncStatus == SyncStatus.PENDING_DELETE) expenseDao.finishDeletion(row.id, row.mutationId)
                    else {
                        val confirmed = expenseWrites.confirmedExpense(row.id).toEntity().copy(cachedForUserId = activeUser)
                        expenseDao.confirmSavedExpense(row, confirmed, Json.encodeToString(Expense.serializer(), draft))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (error.hasEditConflict()) {
                        expenseDao.finishMutation(row.id, row.mutationId, SyncStatus.CONFLICT)
                    } else {
                        allSuccess = false
                        android.util.Log.w("NetworkSyncWorker", "Expense write pending", error)
                    }
                }
            }

            try {
                avatarWrites.sync(activeUser)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                allSuccess = false
                android.util.Log.w("NetworkSyncWorker", "Avatar upload pending")
            }
            android.util.Log.d("NetworkSyncWorker", "Offline sync completed. allSuccess=$allSuccess")
            return if (allSuccess) Result.success() else Result.retry()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("NetworkSyncWorker", "Unexpected error while syncing", error)
            return Result.retry()
        }
    }

    private fun Throwable.hasEditConflict() = generateSequence(this) { it.cause }.any { it is TripEditConflict }

    private suspend fun cleanupRemovedReview(row: ReviewEntity) {
        val prefix = "reviews/${row.destinationId}/${row.id}/"
        val completedUploads = row.imageUrls.mapNotNull(storage::pathOf).filter { it.startsWith(prefix) }
        storage.deleteImages(completedUploads + row.localImageUris.map { reviewUploadPath(row, it) })
        row.localImageUris.forEach(::deleteLocalUri)
        reviewDao.deleteReview(row.id)
    }

    private fun reviewUploadPath(row: ReviewEntity, uri: String): String {
        val name = java.util.UUID.nameUUIDFromBytes(uri.toByteArray())
        return "reviews/${row.destinationId}/${row.id}/$name.jpg"
    }

    private fun deleteLocalUri(uriString: String) {
        val uri = android.net.Uri.parse(uriString)
        if (uri.scheme == "file") {
            runCatching { File(uri.path ?: return).delete() }
        }
    }
}
