package com.example.travelmate.data.repository

import com.example.travelmate.data.remote.SupabaseService
import com.example.travelmate.data.remote.FirestoreTripWrites
import com.example.travelmate.data.model.TripInfoPatch
import com.example.travelmate.data.model.TripEditConflict
import com.example.travelmate.domain.model.SaveReceipt
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.flow
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.withPermit
import com.example.travelmate.domain.model.Expense
import com.example.travelmate.domain.model.ItineraryDay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripActivity
import com.example.travelmate.domain.model.TripLog
import com.example.travelmate.domain.model.TripMember
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

import com.example.travelmate.data.local.ExpenseDao
import com.example.travelmate.data.local.SyncStatus
import com.example.travelmate.data.local.TripDao
import com.example.travelmate.data.model.toEntity
import com.example.travelmate.data.model.toDomainModel
import com.example.travelmate.worker.OfflineSyncScheduler
import android.content.Context
import androidx.room.withTransaction
import com.example.travelmate.data.local.AppDatabase
import com.example.travelmate.data.local.TripEntity
import com.example.travelmate.data.local.ExpenseEntity
import dagger.hilt.android.qualifiers.ApplicationContext

class TripRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val supabaseService: SupabaseService,
    private val tripWrites: FirestoreTripWrites,
    private val tripDao: TripDao,
    private val database: AppDatabase,
    private val expenseDao: ExpenseDao,
    @param:ApplicationContext private val context: Context
) : TripRepository {

    private val tripsRef = firestore.collection("trips")
    private val expensesRef = firestore.collection("expenses")
    private val tripMembersRef = firestore.collection("tripMembers")
    private val userTripsRef = firestore.collection("userTrips")
    private val inviteCodesRef = firestore.collection("inviteCodes")
    private val shareTokensRef = firestore.collection("shareTokens")
    private val usersRef = firestore.collection("users")
    private val tripLogsRef = firestore.collection("tripLogs")

    private fun tripMembers(tripId: String) =
        tripMembersRef.document(tripId).collection("members")

    private fun userTrips(userId: String) =
        userTripsRef.document(userId).collection("trips")

    private fun tripLogs(tripId: String) =
        tripLogsRef.document(tripId).collection("logs")

    private fun enqueueSync() {
        OfflineSyncScheduler.enqueue(context)
    }

    private suspend fun stageTrip(row: TripEntity, prepare: (TripEntity?) -> TripEntity) = database.withTransaction {
        val current = tripDao.getTripById(row.id)
        require(current == null || current.cachedForUserId == row.cachedForUserId || current.syncStatus == SyncStatus.SYNCED) {
            "Chuyến đi đang chờ đồng bộ từ tài khoản khác trên thiết bị."
        }
        tripDao.insertTrip(prepare(current))
    }

    private suspend fun stageExpense(row: ExpenseEntity, prepare: (ExpenseEntity?) -> ExpenseEntity) = database.withTransaction {
        val current = expenseDao.getExpenseById(row.id)
        require(current == null || current.pendingActorUid.ifBlank { current.userId } == row.pendingActorUid ||
            current.syncStatus == SyncStatus.SYNCED) { "Khoản chi đang chờ đồng bộ từ tài khoản khác trên thiết bị." }
        expenseDao.insertExpense(prepare(current))
    }

    private fun requireUid(): String = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        ?: error("Bạn cần đăng nhập lại.")

    private fun <T> write(action: suspend () -> T): Flow<NetworkResult<T>> = flow {
        emit(NetworkResult.Loading)
        try {
            emit(NetworkResult.Success(action()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emit(NetworkResult.Error(error.message ?: "Chưa lưu được thay đổi.", error))
        }
    }.flowOn(Dispatchers.IO)

    override fun applyOptimizedDay(
        tripId: String, dayIndex: Int, expected: ItineraryDay, activities: List<TripActivity>
    ): Flow<NetworkResult<Unit>> = write {
        require(activities.size == expected.activities.size && activities.map { it.id }.distinct().size == activities.size) {
            "Danh sách hoạt động không hợp lệ."
        }
        require(activities.map { it.copy(latitude = null, longitude = null) }.sortedBy { it.id } ==
            expected.activities.map { it.copy(latitude = null, longitude = null) }.sortedBy { it.id }) {
            "Tối ưu chỉ đổi thứ tự và bổ sung tọa độ."
        }
        require(expected.activities.indices.all { index ->
            val activity = expected.activities[index]
            !activity.timeFixed || activity.time.isBlank() || activities[index].id == activity.id
        }) { "Không được di chuyển hoạt động có giờ cố định." }
        tripWrites.updateItinerary(tripId, requireUid()) { trip ->
            require(trip.itinerary.getOrNull(dayIndex) == expected) { "Lịch trình đã thay đổi. Mở lại để tối ưu bản mới." }
            trip.itinerary.mapIndexed { index, day -> if (index == dayIndex) day.copy(activities = activities) else day }
        }
    }

    override fun createTrip(trip: Trip): Flow<NetworkResult<String>> = write {
        val uid = requireUid()
        require(trip.userId == uid) { "Tài khoản không khớp chuyến đi." }
        val saved = trip.copy(
            id = trip.id.ifBlank { tripsRef.document().id },
            shareToken = "t_" + UUID.randomUUID().toString().replace("-", "").take(12),
            inviteCode = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        )
        val row = saved.toEntity(SyncStatus.PENDING_CREATE, uid).copy(mutationId = UUID.randomUUID().toString())
        stageTrip(row) { existing -> existing ?: row }
        enqueueSync()
        saved.id
    }

    override fun getUserTrips(userId: String): Flow<NetworkResult<List<Trip>>> = callbackFlow {
        android.util.Log.d("TripRepo", "Initiating getUserTrips listener for $userId")
        trySend(NetworkResult.Loading)

        val localCacheJob = launch {
            tripDao.observeTripsForUser(userId).collect { entities ->
                val trips = entities
                    .map { entity ->
                        entity.toDomainModel().let { trip ->
                            trip.copy(status = trip.getCalculatedStatus())
                        }
                    }
                    .sortedByDescending { it.createdAt }
                trySend(NetworkResult.Success(trips))
            }
        }

        var migrationChecked = false
        var refreshJob: Job? = null
        val registration = userTrips(userId).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                android.util.Log.e("TripRepo", "Firestore listener cancelled: ${error.message}")
                // Room remains the source of data while Firestore is unavailable.
                trySend(NetworkResult.Error("Chưa cập nhật được danh sách chuyến đi từ máy chủ.", error))
                return@addSnapshotListener
            }

            if (snapshot == null) return@addSnapshotListener
            val confirmed = !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites()
            val tripIds = snapshot.documents.map { it.id }
            refreshJob?.cancel()
            refreshJob = launch {
                try {
                    if (confirmed && tripIds.isEmpty() && !migrationChecked) {
                        migrationChecked = true
                        val legacyTrips = tripsRef.whereEqualTo("userId", userId).get().await().documents
                        if (legacyTrips.isNotEmpty()) {
                            val userSnapshot = usersRef.document(userId).get().await()
                            val userName = userSnapshot.getString("fullName")
                                ?: userSnapshot.getString("displayName")
                                ?: "Traveler"
                            val userPhotoUrl = userSnapshot.getString("photoUrl")
                            val batch = firestore.batch()
                            legacyTrips.forEach { doc ->
                                val tripId = doc.id
                                val member = TripMember(
                                    userId = userId,
                                    tripId = tripId,
                                    role = TripMember.ROLE_OWNER,
                                    status = TripMember.STATUS_JOINED,
                                    userName = userName,
                                    userPhotoUrl = userPhotoUrl
                                )
                                batch.set(userTrips(userId).document(tripId), mapOf("tripId" to tripId), SetOptions.merge())
                                batch.set(tripMembers(tripId).document(userId), member, SetOptions.merge())
                            }
                            batch.commit().await()
                            return@launch
                        }
                    }

                    val gate = kotlinx.coroutines.sync.Semaphore(6)
                    val trips = coroutineScope {
                        tripIds.map { id ->
                            async { gate.withPermit {
                                try {
                                    tripsRef.document(id).get(if (confirmed) Source.SERVER else Source.DEFAULT).await().toObject(Trip::class.java)
                                        ?.copy(id = id)
                                        ?.let { it.copy(status = it.getCalculatedStatus()) }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (e: Exception) {
                                    android.util.Log.e("TripRepo", "Individual fetch error for $id", e)
                                    null
                                }
                            } }
                        }.awaitAll().filterNotNull()
                    }
                    val orderedTrips = trips.distinctBy { it.id }.sortedByDescending { it.createdAt }
                    withContext(Dispatchers.IO) {
                        tripDao.reconcileRemoteTrips(
                            userId,
                            orderedTrips.map { it.toEntity(SyncStatus.SYNCED, userId) },
                            complete = confirmed && orderedTrips.size == tripIds.size
                        )
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    android.util.Log.e("TripRepo", "Sync flow crashed", e)
                    trySend(NetworkResult.Error("Chưa cập nhật được danh sách chuyến đi từ máy chủ.", e))
                }
            }
        }

        awaitClose {
            localCacheJob.cancel()
            registration.remove()
        }
    }

    override fun getTripById(tripId: String): Flow<NetworkResult<Trip>> = callbackFlow {
        if (tripId.isBlank() || '/' in tripId) {
            trySend(NetworkResult.Error("Mã chuyến đi không hợp lệ."))
            close()
            return@callbackFlow
        }
        val uid = try { requireUid() } catch (error: Exception) {
            trySend(NetworkResult.Error("Bạn cần đăng nhập lại.", error))
            close()
            return@callbackFlow
        }
        trySend(NetworkResult.Loading)
        var accessDenied = false
        var receivedRemote = false
        var tripRegistration: com.google.firebase.firestore.ListenerRegistration? = null
        var cacheWrite: Job? = null
        var membershipCheck: Job? = null
        val local = launch {
            tripDao.observeTripById(tripId, uid).collect { entity ->
                if (!accessDenied && entity != null) {
                    val trip = entity.toDomainModel()
                    trySend(NetworkResult.Success(trip.copy(status = trip.getCalculatedStatus())))
                }
            }
        }
        val membership = tripMembers(tripId).document(uid).addSnapshotListener(MetadataChanges.INCLUDE) { member, error ->
            if (error != null) {
                trySend(NetworkResult.Error("Chưa kiểm tra được quyền xem chuyến đi.", error))
                return@addSnapshotListener
            }
            if (member == null) return@addSnapshotListener
            membershipCheck?.cancel()
            if (member.getString("status") != TripMember.STATUS_JOINED) {
                if (!member.metadata.isFromCache) {
                    // A trip created on this device may still be waiting for its member document.
                    membershipCheck = launch {
                        val pending = withContext(Dispatchers.IO) { tripDao.getTripById(tripId) }
                        if (pending?.cachedForUserId == uid && pending.syncStatus == SyncStatus.PENDING_CREATE) return@launch
                        accessDenied = true
                        tripRegistration?.remove()
                        tripRegistration = null
                        cacheWrite?.cancel()
                        trySend(NetworkResult.Error("Bạn không còn thuộc nhóm chuyến đi này."))
                    }
                }
                return@addSnapshotListener
            }
            accessDenied = false
            if (tripRegistration != null) return@addSnapshotListener
            tripRegistration = tripsRef.document(tripId).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, tripError ->
                if (tripError != null) {
                    trySend(NetworkResult.Error("Chưa cập nhật được chuyến đi từ máy chủ.", tripError))
                    return@addSnapshotListener
                }
                if (accessDenied || snapshot == null) return@addSnapshotListener
                val trip = try { snapshot.toObject(Trip::class.java)?.copy(id = snapshot.id) } catch (error: Exception) {
                    trySend(NetworkResult.Error("Chưa đọc được thông tin chuyến đi.", error))
                    return@addSnapshotListener
                }
                if (trip == null && !snapshot.metadata.isFromCache) {
                    accessDenied = true
                    cacheWrite?.cancel()
                    trySend(NetworkResult.Error("Không tìm thấy chuyến đi."))
                } else if (trip != null && !snapshot.metadata.hasPendingWrites() && (!receivedRemote || !snapshot.metadata.isFromCache)) {
                    if (!snapshot.metadata.isFromCache) receivedRemote = true
                    cacheWrite?.cancel()
                    cacheWrite = launch(Dispatchers.IO) {
                        if (requireUid() == uid) tripDao.cacheRemoteTrip(trip.toEntity(SyncStatus.SYNCED, uid))
                    }
                }
            }
        }
        awaitClose {
            local.cancel()
            membershipCheck?.cancel()
            cacheWrite?.cancel()
            membership.remove()
            tripRegistration?.remove()
        }
    }

    override fun updateTrip(before: Trip, after: Trip): Flow<NetworkResult<SaveReceipt>> = write {
        val uid = requireUid()
        require(before.id == after.id && after.id.isNotBlank())
        if (TripInfoPatch(before, after).isEmpty) return@write SaveReceipt.Synced
        val baseline = Json.encodeToString(Trip.serializer(), before)
        val row = after.toEntity(SyncStatus.PENDING_UPDATE, uid).copy(
            mutationId = UUID.randomUUID().toString(),
            mutationBase = baseline
        )
        stageTrip(row) { current ->
            require(current?.syncStatus !in listOf(SyncStatus.PENDING_DELETE, SyncStatus.CONFLICT)) {
                "Chuyến đi đang chờ xóa hoặc có thay đổi bị xung đột. Kiểm tra Trạng thái đồng bộ."
            }
            val cached = current?.takeIf { it.cachedForUserId == uid }?.toDomainModel()
            val safeLocal = after.copy(
                userId = cached?.userId ?: before.userId,
                coverImageUrl = cached?.coverImageUrl ?: before.coverImageUrl,
                galleryUrls = cached?.galleryUrls ?: before.galleryUrls,
                shareToken = cached?.shareToken ?: before.shareToken,
                inviteCode = cached?.inviteCode ?: before.inviteCode,
                itinerary = if (before.startDate == after.startDate && before.endDate == after.endDate)
                    cached?.itinerary ?: before.itinerary else after.itinerary
            )
            safeLocal.toEntity(
                if (current?.syncStatus == SyncStatus.PENDING_CREATE) SyncStatus.PENDING_CREATE
                else SyncStatus.PENDING_UPDATE, uid
            ).copy(mutationId = row.mutationId, mutationBase = current?.mutationBase ?: baseline)
        }
        enqueueSync()
        SaveReceipt.Pending
    }

    override fun updateTripCover(tripId: String, expectedUrl: String, url: String): Flow<NetworkResult<Unit>> = write {
        tripWrites.updateCover(requireUid(), tripId, expectedUrl, url)
    }

    override fun deleteTrip(tripId: String): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        val cached = tripDao.getTripById(tripId)?.takeIf { it.cachedForUserId == uid }
        if (cached == null) {
            deleteTripDataRemotely(tripId)
        } else {
            require(cached.userId == uid) { "Chỉ chủ chuyến được xóa chuyến đi." }
            stageTrip(cached) { current ->
                (current ?: cached).copy(syncStatus = SyncStatus.PENDING_DELETE, mutationId = UUID.randomUUID().toString(), mutationBase = null)
            }
            enqueueSync()
        }
    }

    override suspend fun cleanupTripImage(tripId: String, url: String) {
        val path = supabaseService.pathOf(url) ?: return
        if (!path.startsWith("trips/$tripId/") && !path.startsWith("gallery/$tripId/")) return
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return
        val member = tripMembers(tripId).document(uid).get().await()
        require(member.getString("status") == TripMember.STATUS_JOINED && member.getString("role") in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)) { "Bạn không có quyền dọn ảnh chuyến đi." }
        val value = tripsRef.document(tripId).get().await().toObject(Trip::class.java) ?: return
        if (value.coverImageUrl == url || url in value.galleryUrls || value.itinerary.any { day -> day.activities.any { it.imageUrl == url } }) return
        val id = "cleanup_" + java.util.UUID.nameUUIDFromBytes(url.toByteArray()).toString()
        val operation = tripsRef.document(tripId).collection("photos").document(id)
        operation.set(mapOf("tripId" to tripId, "url" to url, "storagePath" to path, "createdAt" to null, "state" to "DELETE_PENDING")).await()
        supabaseService.deleteImages(listOf(path))
        operation.delete().await()
    }

    override suspend fun deleteTripDataRemotely(tripId: String) {
        val root = tripsRef.document(tripId)
        val uid = requireUid()
        val owner = tripMembers(tripId).document(uid)
        val value = firestore.runTransaction { tx ->
            val snapshot = tx.get(root)
            val trip = snapshot.toObject(Trip::class.java) ?: return@runTransaction null
            val membership = tx.get(owner)
            if (trip.userId != uid || membership.getString("role") != TripMember.ROLE_OWNER ||
                membership.getString("status") != TripMember.STATUS_JOINED) {
                throw TripEditConflict("Bạn không còn là chủ chuyến đi.")
            }
            val invitations = listOfNotNull(
                trip.inviteCode.takeIf(String::isNotBlank)?.let(inviteCodesRef::document),
                trip.shareToken.takeIf(String::isNotBlank)?.let(shareTokensRef::document)
            ).filter { tx.get(it).exists() }
            if (snapshot.getBoolean("deleting") != true) tx.update(root, "deleting", true)
            invitations.forEach { tx.update(it, "disabled", true) }
            trip
        }.await() ?: return
        val photos = root.collection("photos").get(Source.SERVER).await().documents
        check(photos.none { it.getString("state") == "UPLOADING" &&
            (it.getLong("uploadStartedAt") ?: 0L) > System.currentTimeMillis() - 120_000 }) {
            "Còn ảnh đang tải. Tác vụ dọn chuyến sẽ thử lại."
        }
        val urls = value.galleryUrls + listOf(value.coverImageUrl) + value.itinerary.flatMap { day -> day.activities.mapNotNull { it.imageUrl } } +
            photos.flatMap { listOfNotNull(it.getString("url"), it.getString("thumbnailUrl")) }
        val paths = urls.mapNotNull(supabaseService::pathOf).filter { it.startsWith("gallery/$tripId/") || it.startsWith("trips/$tripId/") }
        supabaseService.deleteImages((paths + supabaseService.tripFiles(tripId)).distinct())
        val members = tripMembers(tripId).get(Source.SERVER).await().documents
        val expenses = expensesRef.whereEqualTo("tripId", tripId).get(Source.SERVER).await().documents
        val logs = tripLogs(tripId).get(Source.SERVER).await().documents
        val stays = root.collection("stays").get(Source.SERVER).await().documents
        // Keep the owner membership and parent alive until child cleanup has completed.
        val children = photos.map { it.reference } + expenses.map { it.reference } + logs.map { it.reference } + stays.map { it.reference } +
            members.filterNot { it.id == uid }.flatMap { listOf(it.reference, userTrips(it.id).document(tripId)) }
        children.chunked(400).forEach { group -> firestore.batch().apply { group.forEach { delete(it) } }.commit().await() }
        firestore.runTransaction { tx ->
            if (!tx.get(root).exists()) return@runTransaction Unit
            val invitations = listOfNotNull(
                value.inviteCode.takeIf(String::isNotBlank)?.let(inviteCodesRef::document),
                value.shareToken.takeIf(String::isNotBlank)?.let(shareTokensRef::document)
            ).filter { tx.get(it).exists() }
            invitations.forEach { tx.delete(it) }
            tx.delete(userTrips(uid).document(tripId))
            tx.delete(owner)
            tx.delete(root)
            Unit
        }.await()
    }

    override fun addActivity(tripId: String, dayIndex: Int, activity: TripActivity): Flow<NetworkResult<Unit>> =
        saveItineraryActivity(tripId, dayIndex, activity, adding = true)

    override fun updateActivity(tripId: String, dayIndex: Int, activity: TripActivity): Flow<NetworkResult<Unit>> =
        saveItineraryActivity(tripId, dayIndex, activity, adding = false)

    private fun saveItineraryActivity(
        tripId: String, dayIndex: Int, activity: TripActivity, adding: Boolean
    ): Flow<NetworkResult<Unit>> = write {
        require(dayIndex >= 0 && activity.title.isNotBlank()) { "Kiểm tra ngày và tên hoạt động." }
        require(com.example.travelmate.domain.model.activityMinute(activity.time) != null) { "Giờ hoạt động không hợp lệ." }
        val edited = if (adding) activity.copy(id = activity.id.ifBlank { tripsRef.document().id }) else activity
        tripWrites.updateItinerary(tripId, requireUid()) { current ->
            val days = current.itinerary.toMutableList()
            if (adding) {
                require(dayIndex < current.durationDays.coerceAtLeast(days.size).coerceAtLeast(1)) { "Ngày nằm ngoài chuyến đi." }
                while (days.size <= dayIndex) days.add(ItineraryDay(dayNumber = days.size + 1))
            }
            val day = days.getOrNull(dayIndex) ?: error("Không tìm thấy ngày.")
            val activities = if (adding) {
                if (day.activities.any { it.id == edited.id }) day.activities else day.activities + edited
            } else {
                require(day.activities.any { it.id == edited.id }) { "Hoạt động đã bị xóa. Hãy tải lại lịch trình." }
                day.activities.map { if (it.id == edited.id) edited.copy(linkedExpenseId = it.linkedExpenseId, done = it.done) else it }
            }
            days[dayIndex] = day.copy(activities = if (activities.any { !it.timeFixed }) activities else activities.sortedBy { parseTimeHelper(it.time) })
            days
        }
    }

    private fun parseTimeHelper(timeStr: String): Int =
        com.example.travelmate.domain.model.activityMinute(timeStr) ?: Int.MAX_VALUE

    override fun toggleActivityDone(tripId: String, dayIndex: Int, activityId: String): Flow<NetworkResult<Unit>> =
        changeActivity(tripId, dayIndex, activityId) { it.copy(done = !it.done) }

    override fun deleteActivity(tripId: String, dayIndex: Int, activityId: String): Flow<NetworkResult<Unit>> =
        changeActivity(tripId, dayIndex, activityId) { null }

    private fun changeActivity(tripId: String, dayIndex: Int, activityId: String, change: (TripActivity) -> TripActivity?) = write {
        tripWrites.updateItinerary(tripId, requireUid()) { trip ->
            val day = trip.itinerary.getOrNull(dayIndex) ?: error("Ngày không còn trong chuyến đi.")
            require(day.activities.any { it.id == activityId }) { "Hoạt động đã thay đổi hoặc bị xóa. Hãy tải lại lịch trình." }
            trip.itinerary.mapIndexed { index, item ->
                if (index != dayIndex) item else item.copy(activities = item.activities.mapNotNull { activity ->
                    if (activity.id == activityId) change(activity) else activity
                })
            }
        }
    }

    override fun addExpense(expense: Expense): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        require(expense.userId == uid)
        val saved = expense.copy(id = expense.id.ifBlank { expensesRef.document().id })
        val row = saved.toEntity(SyncStatus.PENDING_CREATE).copy(
            pendingActorUid = uid, cachedForUserId = uid, mutationId = UUID.randomUUID().toString()
        )
        stageExpense(row) { current -> current ?: row }
        enqueueSync()
    }

    override fun updateExpense(expense: Expense): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        val row = expense.toEntity(SyncStatus.PENDING_UPDATE).copy(
            pendingActorUid = uid, cachedForUserId = uid, mutationId = UUID.randomUUID().toString()
        )
        stageExpense(row) { current ->
            require(current != null && current.syncStatus != SyncStatus.PENDING_DELETE &&
                current.userId == expense.userId && current.tripId == expense.tripId) { "Khoản chi đã thay đổi hoặc bị xóa." }
            require(current.userId == uid || current.cachedForUserId == uid) { "Bạn không có quyền sửa khoản chi này." }
            require(current.syncStatus != SyncStatus.CONFLICT) { "Khoản chi có xung đột. Kiểm tra Trạng thái đồng bộ." }
            row.copy(
                syncStatus = if (current.syncStatus == SyncStatus.PENDING_CREATE) SyncStatus.PENDING_CREATE else SyncStatus.PENDING_UPDATE,
                mutationBase = current.mutationBase ?: Json.encodeToString(Expense.serializer(), current.toDomainModel())
            )
        }
        enqueueSync()
    }

    override fun deleteExpense(expenseId: String): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        val current = expenseDao.getExpenseById(expenseId) ?: error("Khoản chi chưa được tải.")
        require(current.userId == uid || current.cachedForUserId == uid) { "Bạn không có quyền xóa khoản chi này." }
        val row = current.copy(
            syncStatus = SyncStatus.PENDING_DELETE, pendingActorUid = uid,
            cachedForUserId = uid, mutationId = UUID.randomUUID().toString()
        )
        stageExpense(row) { row }
        enqueueSync()
    }

    override fun getTripExpenses(tripId: String): Flow<NetworkResult<List<Expense>>> = callbackFlow {
        trySend(NetworkResult.Loading)
        val uid = requireUid()
        val localCacheJob = launch {
            expenseDao.observeExpensesForTrip(tripId, uid).collect { entities ->
                trySend(NetworkResult.Success(entities.map { it.toDomainModel() }))
            }
        }
        val registration = expensesRef.whereEqualTo("tripId", tripId).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                android.util.Log.w("TripRepo", "Trip expense listener unavailable: ${error.message}")
                trySend(NetworkResult.Error("Chưa cập nhật được chi tiêu từ máy chủ.", error))
                return@addSnapshotListener
            }
            try {
                val list = snapshot?.documents?.mapNotNull { it.toObject(Expense::class.java)?.copy(id = it.id) }.orEmpty()
                launch {
                    withContext(Dispatchers.IO) {
                        expenseDao.reconcileRemoteExpensesForTrip(
                            tripId,
                            list.map { it.toEntity(SyncStatus.SYNCED).copy(cachedForUserId = uid) },
                            complete = snapshot != null && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && snapshot.size() == list.size,
                            uid = uid
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("TripRepo", "Error mapping expenses for trip $tripId", e)
                trySend(NetworkResult.Error("Chưa đọc được chi tiêu của chuyến đi.", e))
            }
        }
        awaitClose {
            localCacheJob.cancel()
            registration.remove()
        }
    }

    override fun getAllExpenses(userId: String): Flow<NetworkResult<List<Expense>>> = callbackFlow {
        trySend(NetworkResult.Loading)
        val localCacheJob = launch {
            expenseDao.observeExpensesForUser(userId).collect { entities ->
                trySend(NetworkResult.Success(entities.map { it.toDomainModel() }))
            }
        }
        val registration = expensesRef.whereEqualTo("userId", userId).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                android.util.Log.w("TripRepo", "All-expenses listener unavailable: ${error.message}")
                return@addSnapshotListener
            }
            try {
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(Expense::class.java)?.copy(id = it.id) }
                    ?.sortedByDescending { it.date }
                    .orEmpty()
                launch {
                    withContext(Dispatchers.IO) {
                        expenseDao.reconcileRemoteExpensesForUser(
                            userId,
                            list.map { it.toEntity(SyncStatus.SYNCED).copy(cachedForUserId = userId) },
                            complete = snapshot != null && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && snapshot.size() == list.size
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("TripRepo", "Error mapping all expenses", e)
            }
        }
        awaitClose {
            localCacheJob.cancel()
            registration.remove()
        }
    }



    override fun uploadImage(path: String, byteArray: ByteArray): Flow<NetworkResult<String>> = callbackFlow {
        trySend(NetworkResult.Loading)
        launch {
            try {
                val url = supabaseService.uploadImage(path, byteArray)
                trySend(NetworkResult.Success(url))
            } catch (e: Exception) {
                trySend(NetworkResult.Error(e.message ?: "Upload failed"))
            } finally {
                close()
            }
        }
        awaitClose()
    }

    override fun getTripMembers(tripId: String): Flow<NetworkResult<List<TripMember>>> = callbackFlow {
        trySend(NetworkResult.Loading)
        val registration = tripMembers(tripId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(NetworkResult.Error("Loi tai thanh vien: ${error.message}"))
                return@addSnapshotListener
            }
            try {
                val members = snapshot?.documents?.mapNotNull { it.toObject(TripMember::class.java)?.copy(userId = it.id) }.orEmpty()
                trySend(NetworkResult.Success(members))
            } catch (e: Exception) {
                android.util.Log.e("TripRepo", "Error mapping members for trip $tripId", e)
            }
        }
        awaitClose { registration.remove() }
    }

    override fun updateMemberRole(tripId: String, userId: String, role: String): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        require(role in listOf(TripMember.ROLE_VIEWER, TripMember.ROLE_EDITOR) && uid != userId) {
            "Vai trò chủ chuyến phải được chuyển bằng chức năng chuyển quyền."
        }
        firestore.runTransaction { tx ->
            requireTripOwner(tx, tripId, uid)
            val target = tripMembers(tripId).document(userId)
            val member = tx.get(target)
            check(member.getString("status") == TripMember.STATUS_JOINED && member.getString("role") != TripMember.ROLE_OWNER) {
                "Thành viên đã thay đổi hoặc rời chuyến."
            }
            tx.update(target, "role", role)
            Unit
        }.await()
    }

    override fun transferOwnership(tripId: String, currentOwnerId: String, newOwnerId: String): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        require(uid == currentOwnerId && newOwnerId != uid)
        firestore.runTransaction { tx ->
            requireTripOwner(tx, tripId, uid)
            val target = tripMembers(tripId).document(newOwnerId)
            val member = tx.get(target)
            check(member.getString("status") == TripMember.STATUS_JOINED && member.getString("role") != TripMember.ROLE_OWNER) {
                "Chỉ có thể chuyển quyền cho thành viên đang tham gia."
            }
            tx.update(tripMembers(tripId).document(uid), "role", TripMember.ROLE_EDITOR)
            tx.update(target, "role", TripMember.ROLE_OWNER)
            tx.update(tripsRef.document(tripId), "userId", newOwnerId)
            Unit
        }.await()
    }

    private fun requireTripOwner(tx: com.google.firebase.firestore.Transaction, id: String, uid: String) {
        val root = tx.get(tripsRef.document(id))
        val owner = tx.get(tripMembers(id).document(uid))
        check(root.getString("userId") == uid && root.getBoolean("deleting") != true &&
            owner.getString("role") == TripMember.ROLE_OWNER && owner.getString("status") == TripMember.STATUS_JOINED
        ) { "Chỉ chủ chuyến hiện tại được thực hiện thao tác này." }
    }

    override fun removeMember(tripId: String, userId: String): Flow<NetworkResult<Unit>> = write {
        val uid = requireUid()
        require(userId != uid) { "Chủ chuyến cần chuyển quyền trước khi rời nhóm." }
        firestore.runTransaction { tx ->
            requireTripOwner(tx, tripId, uid)
            val target = tripMembers(tripId).document(userId)
            check(tx.get(target).getString("role") != TripMember.ROLE_OWNER)
            tx.delete(target)
            tx.delete(userTrips(userId).document(tripId))
            Unit
        }.await()
    }

    override fun joinTripByInviteCode(inviteCode: String, userId: String, userName: String, userPhotoUrl: String?): Flow<NetworkResult<String>> =
        joinTrip("inviteCodes", inviteCode.trim().uppercase(), userId, userName, userPhotoUrl)

    override fun joinTripByShareToken(shareToken: String, userId: String, userName: String, userPhotoUrl: String?): Flow<NetworkResult<String>> =
        joinTrip("shareTokens", shareToken.trim(), userId, userName, userPhotoUrl)

    private fun joinTrip(collection: String, code: String, uid: String, userName: String, photo: String?) = write {
        require(requireUid() == uid)
        require(code.isNotBlank() && '/' !in code && code.length <= 100) { "Mã mời không hợp lệ." }
        val invitation = firestore.collection(collection).document(code)
        firestore.runTransaction { tx ->
            val entry = tx.get(invitation)
            val id = entry.getString("tripId") ?: error("Mã mời không còn hiệu lực.")
            check(entry.getBoolean("disabled") != true) { "Chuyến đi đang được xóa." }
            val memberRef = tripMembers(id).document(uid)
            val existing = tx.get(memberRef)
            if (existing.getString("status") != TripMember.STATUS_JOINED) {
                val member = TripMember(
                    userId = uid, tripId = id, role = TripMember.ROLE_VIEWER, status = TripMember.STATUS_JOINED,
                    userName = userName, userPhotoUrl = photo
                )
                val fields = mapOf(
                    "userId" to member.userId, "tripId" to member.tripId, "role" to member.role, "status" to member.status,
                    "userName" to member.userName, "userPhotoUrl" to member.userPhotoUrl, "joinedAt" to member.joinedAt,
                    "invitationCollection" to collection, "invitationCode" to code
                )
                tx.set(memberRef, fields)
            }
            tx.set(userTrips(uid).document(id), mapOf("tripId" to id, "joinedAt" to System.currentTimeMillis()))
            id
        }.await()
    }

    override fun leaveTrip(tripId: String, userId: String): Flow<NetworkResult<Unit>> = write {
        require(requireUid() == userId)
        val own = tripMembers(tripId).document(userId)
        val member = own.get(Source.SERVER).await()
        if (member.getString("role") == TripMember.ROLE_OWNER) {
            check(tripMembers(tripId).get(Source.SERVER).await().size() == 1) { "Chuyển quyền chủ chuyến trước khi rời nhóm." }
            deleteTripDataRemotely(tripId)
        } else {
            firestore.runTransaction { tx ->
                check(tx.get(own).getString("role") != TripMember.ROLE_OWNER) { "Bạn vừa được chuyển quyền chủ chuyến." }
                tx.delete(own)
                tx.delete(userTrips(userId).document(tripId))
                Unit
            }.await()
        }
    }

    override fun getTripLogs(tripId: String): Flow<NetworkResult<List<TripLog>>> = callbackFlow {
        trySend(NetworkResult.Loading)
        val registration = tripLogs(tripId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(NetworkResult.Error(error.message ?: "Failed to fetch logs"))
                    return@addSnapshotListener
                }
                try {
                    val logs = snapshot?.documents?.mapNotNull { it.toObject(TripLog::class.java)?.copy(id = it.id) }.orEmpty()
                    trySend(NetworkResult.Success(logs))
                } catch (e: Exception) {
                    android.util.Log.e("TripRepo", "Error mapping trip logs", e)
                }
            }
        awaitClose { registration.remove() }
    }

    override fun addTripLog(log: TripLog): Flow<NetworkResult<Unit>> = callbackFlow {
        val logId = log.id.ifEmpty { tripLogs(log.tripId).document().id }
        tripLogs(log.tripId).document(logId).set(log.copy(id = logId))
            .addOnSuccessListener {
                trySend(NetworkResult.Success(Unit))
                close()
            }
            .addOnFailureListener {
                trySend(NetworkResult.Error("Failed to add log"))
                close()
            }
        awaitClose()
    }

    override suspend fun updateUserInTripMembers(userId: String, newName: String, newPhotoUrl: String?) {
        try {
            val snapshot = userTrips(userId).get().await()
            if (!snapshot.isEmpty) {
                val batch = firestore.batch()
                snapshot.documents.forEach { doc ->
                    val updates = mapOf("userName" to newName, "userPhotoUrl" to newPhotoUrl)
                    batch.update(tripMembers(doc.id).document(userId), updates)
                }
                batch.commit().await()
                android.util.Log.d("TripRepo", "Successfully updated user info in ${snapshot.size()} trip member locations")
            }
        } catch (e: Exception) {
            android.util.Log.e("TripRepo", "Error updating user info in trip members: ${e.message}")
        }
    }
}
