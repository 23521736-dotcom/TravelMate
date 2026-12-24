package com.example.travelmate.data.repository

import com.example.travelmate.domain.model.Notification
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.util.NetworkResult
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject

class NotificationRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : NotificationRepository {

    private val notificationsRef = firestore.collection("notifications")

    private fun userNotifications(userId: String) =
        notificationsRef.document(userId).collection("items")

    override fun getUnreadNotifications(userId: String): Flow<NetworkResult<List<Notification>>> = callbackFlow {
        trySend(NetworkResult.Loading)
        val registration = userNotifications(userId).whereEqualTo("isRead", false).limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) trySend(NetworkResult.Error("Chưa tải được thông báo"))
                else try {
                    trySend(NetworkResult.Success(snapshot?.documents.orEmpty().mapNotNull {
                        it.toObject(Notification::class.java)?.copy(id = it.id)
                    }))
                } catch (e: Exception) {
                    trySend(NetworkResult.Error("Chưa tải được thông báo", e))
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun addNotificationIfAbsent(notification: Notification) {
        require(notification.id.isNotBlank())
        val ref = userNotifications(notification.userId).document(notification.id)
        firestore.runTransaction { transaction ->
            if (!transaction.get(ref).exists()) transaction.set(ref, notification)
            Unit
        }.await()
    }

    override fun getUserNotifications(userId: String) = observeNotificationWindow(userId, 40)

    override fun observeNotificationWindow(userId: String, limit: Int): Flow<NetworkResult<List<Notification>>> = callbackFlow {
        trySend(NetworkResult.Loading)

        val registration = userNotifications(userId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .orderBy(com.google.firebase.firestore.FieldPath.documentId(), Query.Direction.DESCENDING).limit(limit.toLong())
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("NotifRepo", "Firestore error: ${error.message}")
                    trySend(NetworkResult.Error(error.message ?: "Loi dong bo thong bao"))
                    return@addSnapshotListener
                }

                try {
                    val list = snapshot?.documents
                        ?.mapNotNull { doc -> doc.toObject(Notification::class.java)?.copy(id = doc.id) }
                        ?: emptyList()
                    android.util.Log.d("NotifRepo", "Successfully fetched ${list.size} notifications")
                    trySend(NetworkResult.Success(list))
                } catch (e: Exception) {
                    android.util.Log.e("NotifRepo", "Error syncing notifications", e)
                    trySend(NetworkResult.Error("Loi dong bo thong bao"))
                }
            }

        awaitClose { registration.remove() }
    }

    override fun markAsRead(userId: String, notificationId: String): Flow<NetworkResult<Unit>> = callbackFlow {
        trySend(NetworkResult.Loading)
        userNotifications(userId).document(notificationId).update("isRead", true)
            .addOnSuccessListener {
                trySend(NetworkResult.Success(Unit))
                close()
            }
            .addOnFailureListener { e ->
                trySend(NetworkResult.Error(e.message ?: "Failed to update notification"))
                close()
            }
        awaitClose()
    }

    override suspend fun getNotification(userId: String, id: String): Notification? =
        userNotifications(userId).document(id).get().await().let { it.toObject(Notification::class.java)?.copy(id = it.id) }

    override suspend fun page(userId: String, after: Notification, limit: Int): List<Notification> =
        userNotifications(userId).orderBy("timestamp", Query.Direction.DESCENDING)
            .orderBy(com.google.firebase.firestore.FieldPath.documentId(), Query.Direction.DESCENDING)
            .startAfter(after.timestamp, after.id).limit(limit.coerceIn(1, 100).toLong()).get().await().documents
            .mapNotNull { it.toObject(Notification::class.java)?.copy(id = it.id) }

    override suspend fun delete(userId: String, ids: List<String>) {
        require(ids.all { it.isNotBlank() && '/' !in it })
        ids.distinct().chunked(400).forEach { group ->
            firestore.batch().apply { group.forEach { delete(userNotifications(userId).document(it)) } }.commit().await()
        }
    }

    override fun markAllAsRead(userId: String): Flow<NetworkResult<Unit>> = flow {
        emit(NetworkResult.Loading)
        try {
            val unread = userNotifications(userId).whereEqualTo("isRead", false).get().await()
            unread.documents.chunked(400).forEach { group ->
                firestore.batch().apply { group.forEach { update(it.reference, "isRead", true) } }.commit().await()
            }
            emit(NetworkResult.Success(Unit))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { emit(NetworkResult.Error("Chưa đánh dấu đã đọc được tất cả thông báo.", e)) }
    }

    override fun addNotification(notification: Notification): Flow<NetworkResult<Unit>> = callbackFlow {
        trySend(NetworkResult.Loading)
        val id = notification.id.ifEmpty { UUID.randomUUID().toString() }
        userNotifications(notification.userId).document(id).set(notification.copy(id = id))
            .addOnSuccessListener {
                trySend(NetworkResult.Success(Unit))
                close()
            }
            .addOnFailureListener { e ->
                trySend(NetworkResult.Error(e.message ?: "Failed to add notification"))
                close()
            }
        awaitClose()
    }
}
