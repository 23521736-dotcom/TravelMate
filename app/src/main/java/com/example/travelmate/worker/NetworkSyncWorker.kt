package com.example.travelmate.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.travelmate.data.local.ExpenseDao
import com.example.travelmate.data.local.ReviewDao
import com.example.travelmate.data.local.SyncStatus
import com.example.travelmate.data.local.TripDao
import com.example.travelmate.data.model.toDomainModel
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripMember
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import com.google.firebase.firestore.FirebaseFirestore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import java.io.File

@HiltWorker
class NetworkSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tripDao: TripDao,
    private val reviewDao: ReviewDao,
    private val expenseDao: ExpenseDao,
    private val firestore: FirebaseFirestore,
    private val tripRepository: TripRepository,
    private val reviewRepository: ReviewRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        android.util.Log.d("NetworkSyncWorker", "Starting offline sync...")
        var allSuccess = true

        try {

        // 1. Sync Trips
        val pendingTrips = tripDao.getPendingSyncTrips()
        for (tripEntity in pendingTrips) {
            when (tripEntity.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    val trip = tripEntity.toDomainModel()
                    if (createTripRemotely(trip)) {
                        tripDao.updateSyncStatus(trip.id, SyncStatus.SYNCED)
                    } else {
                        allSuccess = false
                    }
                }
                SyncStatus.PENDING_UPDATE -> {
                    val trip = tripEntity.toDomainModel()
                    if (updateTripRemotely(trip)) {
                        tripDao.updateSyncStatus(trip.id, SyncStatus.SYNCED)
                    } else {
                        allSuccess = false
                    }
                }
                SyncStatus.PENDING_DELETE -> {
                    if (deleteTripRemotely(tripEntity.id)) {
                        tripDao.deleteTrip(tripEntity.id)
                    } else {
                        allSuccess = false
                    }
                }
                else -> {}
            }
        }

        // 2. Sync Reviews
        val pendingReviews = reviewDao.getPendingSyncReviews()
        for (reviewEntity in pendingReviews) {
            if (reviewEntity.syncStatus == SyncStatus.PENDING_CREATE) {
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
                        val path = "reviews/${reviewEntity.destinationId}/${System.currentTimeMillis()}.jpg"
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
                    } catch (e: Exception) {
                        uploadFailed = true
                        break
                    }
                }
                
                if (!uploadFailed) {
                    val finalReview = reviewEntity.toDomainModel().copy(imageUrls = uploadedUrls)
                    val result = reviewRepository.addReview(finalReview).first { it !is NetworkResult.Loading }
                    if (result is NetworkResult.Success) {
                        reviewDao.markSynced(reviewEntity.id, uploadedUrls)
                    } else {
                        allSuccess = false
                    }
                } else {
                    allSuccess = false
                }
            }
        }

        // 3. Sync Expenses
        val pendingExpenses = expenseDao.getPendingSyncExpenses()
        for (expenseEntity in pendingExpenses) {
            when (expenseEntity.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    val expense = expenseEntity.toDomainModel()
                    if (upsertExpenseRemotely(expense)) {
                        expenseDao.updateSyncStatus(expense.id, SyncStatus.SYNCED)
                    } else {
                        allSuccess = false
                    }
                }
                SyncStatus.PENDING_UPDATE -> {
                    val expense = expenseEntity.toDomainModel()
                    if (upsertExpenseRemotely(expense)) {
                        expenseDao.updateSyncStatus(expense.id, SyncStatus.SYNCED)
                    } else {
                        allSuccess = false
                    }
                }
                SyncStatus.PENDING_DELETE -> {
                    if (deleteExpenseRemotely(expenseEntity.id)) {
                        expenseDao.deleteExpense(expenseEntity.id)
                    } else {
                        allSuccess = false
                    }
                }
                else -> {}
            }
        }

            android.util.Log.d("NetworkSyncWorker", "Offline sync completed. allSuccess=$allSuccess")
            return if (allSuccess) Result.success() else Result.retry()
        } catch (error: Exception) {
            android.util.Log.e("NetworkSyncWorker", "Unexpected error while syncing", error)
            return Result.retry()
        }
    }

    private suspend fun createTripRemotely(trip: Trip): Boolean = runCatching {
        val usersRef = firestore.collection("users")
        val userTripsRef = firestore.collection("userTrips")
        val tripMembersRef = firestore.collection("tripMembers")
        val userSnapshot = usersRef.document(trip.userId).get().await()
        val member = TripMember(
            userId = trip.userId,
            tripId = trip.id,
            role = TripMember.ROLE_OWNER,
            status = TripMember.STATUS_JOINED,
            userName = userSnapshot.getString("fullName")
                ?: userSnapshot.getString("displayName")
                ?: "Traveler",
            userPhotoUrl = userSnapshot.getString("photoUrl")
        )
        firestore.batch().apply {
            set(firestore.collection("trips").document(trip.id), trip)
            set(tripMembersRef.document(trip.id).collection("members").document(trip.userId), member)
            set(userTripsRef.document(trip.userId).collection("trips").document(trip.id), mapOf("tripId" to trip.id, "joinedAt" to System.currentTimeMillis()))
            set(firestore.collection("inviteCodes").document(trip.inviteCode), mapOf("tripId" to trip.id))
            set(firestore.collection("shareTokens").document(trip.shareToken), mapOf("tripId" to trip.id))
        }.commit().await()
    }.onFailure { android.util.Log.w("NetworkSyncWorker", "Trip create sync failed", it) }.isSuccess

    private suspend fun updateTripRemotely(trip: Trip): Boolean = runCatching {
        firestore.collection("trips").document(trip.id).set(trip).await()
    }.isSuccess

    private suspend fun deleteTripRemotely(tripId: String): Boolean = runCatching {
        val tripRef = firestore.collection("trips").document(tripId)
        val trip = tripRef.get().await().toObject(Trip::class.java)
        val members = firestore.collection("tripMembers").document(tripId).collection("members").get().await().documents
        val expenses = firestore.collection("expenses").whereEqualTo("tripId", tripId).get().await().documents
        val logs = firestore.collection("tripLogs").document(tripId).collection("logs").get().await().documents
        firestore.batch().apply {
            if (trip != null) {
                if (trip.inviteCode.isNotEmpty()) delete(firestore.collection("inviteCodes").document(trip.inviteCode))
                if (trip.shareToken.isNotEmpty()) delete(firestore.collection("shareTokens").document(trip.shareToken))
            }
            members.forEach { member ->
                delete(firestore.collection("userTrips").document(member.id).collection("trips").document(tripId))
                delete(member.reference)
            }
            expenses.forEach { delete(it.reference) }
            logs.forEach { delete(it.reference) }
            delete(tripRef)
        }.commit().await()
    }.isSuccess

    private suspend fun upsertExpenseRemotely(expense: com.example.travelmate.domain.model.Expense): Boolean = runCatching {
        firestore.collection("expenses").document(expense.id).set(expense).await()
    }.isSuccess

    private suspend fun deleteExpenseRemotely(expenseId: String): Boolean = runCatching {
        firestore.collection("expenses").document(expenseId).delete().await()
    }.isSuccess

    private fun deleteLocalUri(uriString: String) {
        val uri = android.net.Uri.parse(uriString)
        if (uri.scheme == "file") {
            runCatching { File(uri.path ?: return).delete() }
        }
    }
}
