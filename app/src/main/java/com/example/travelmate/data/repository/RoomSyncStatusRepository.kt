package com.example.travelmate.data.repository

import android.content.Context
import androidx.work.WorkManager
import com.example.travelmate.data.local.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.worker.OfflineSyncScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class RoomSyncStatusRepository @Inject constructor(
    @ApplicationContext private val context: Context, private val auth: AuthRepository,
    private val trips: TripDao, private val expenses: ExpenseDao, private val reviews: ReviewDao,
    private val mediaQueue: MediaUploadStore, private val avatarUploads: AvatarUploadStore
) : SyncStatusRepository {
    override suspend fun overview(): SyncOverview = withContext(Dispatchers.IO) {
        val uid = auth.getCurrentUser()?.uid ?: error("Bạn cần đăng nhập lại.")
        val pending = trips.getPendingSyncTrips().filter { it.cachedForUserId == uid || (it.cachedForUserId.isBlank() && it.userId == uid) }
            .map { PendingSyncItem(it.id, it.name, "Chuyến đi", it.syncStatus.name) } +
            expenses.getPendingSyncExpenses().filter { it.pendingActorUid.ifBlank { it.userId } == uid }
                .map { PendingSyncItem(it.id, it.description, "Chi tiêu", it.syncStatus.name) } +
            reviews.getPendingSyncReviews().filter { it.userId == uid }.map { PendingSyncItem(it.id, it.comment.take(80), "Đánh giá", it.syncStatus.name) }
        val jobs = WorkManager.getInstance(context).getWorkInfosForUniqueWork("travelmate_offline_sync").get()
        val avatar = avatarUploads.pending(uid)?.let {
            PendingSyncItem(it.id, "Ảnh đại diện", "Hồ sơ", if (it.conflict) "CONFLICT" else "PENDING_UPDATE")
        }
        SyncOverview(pending + listOfNotNull(avatar), jobs.firstOrNull { !it.state.isFinished }?.state?.name ?: jobs.lastOrNull()?.state?.name.orEmpty(), mediaQueue.list(uid).size)
    }
    override fun retry() { OfflineSyncScheduler.enqueue(context) }

    override suspend fun discardConflict(item: PendingSyncItem): Unit = withContext(Dispatchers.IO) {
        val uid = auth.getCurrentUser()?.uid ?: error("Bạn cần đăng nhập lại.")
        val removed = when (item.kind) {
            "Chuyến đi" -> trips.discardConflict(item.id, uid)
            "Chi tiêu" -> expenses.discardConflict(item.id, uid)
            "Hồ sơ" -> if (avatarUploads.remove(uid, item.id, onlyConflict = true)) 1 else 0
            else -> 0
        }
        check(removed == 1) { "Bản chờ này đã thay đổi. Hãy tải lại." }
    }
}
