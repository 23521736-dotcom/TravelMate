package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.Notification
import com.example.travelmate.util.NetworkResult
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    suspend fun getNotification(userId: String, id: String): Notification?
    suspend fun page(userId: String, after: Notification, limit: Int = 40): List<Notification>
    suspend fun delete(userId: String, ids: List<String>)

    fun getUserNotifications(userId: String): Flow<NetworkResult<List<Notification>>>
    fun observeNotificationWindow(userId: String, limit: Int): Flow<NetworkResult<List<Notification>>> = getUserNotifications(userId)
    fun getUnreadNotifications(userId: String): Flow<NetworkResult<List<Notification>>>
    fun markAsRead(userId: String, notificationId: String): Flow<NetworkResult<Unit>>
    fun markAllAsRead(userId: String): Flow<NetworkResult<Unit>>
    fun addNotification(notification: Notification): Flow<NetworkResult<Unit>>
    suspend fun addNotificationIfAbsent(notification: Notification)
}
