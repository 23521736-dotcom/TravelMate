package com.example.travelmate.trips

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.domain.model.Notification
import com.example.travelmate.domain.model.User
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.ui.viewmodel.NotificationViewModel
import com.example.travelmate.util.NetworkResult
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class NotificationDetailRegressionTest {
    @Test fun detailWaitsPastLoadingMarksReadAndMissingIdStopsSpinner() {
        val device = InstrumentationRegistry.getInstrumentation()
        val reads = AtomicInteger()
        val notice = Notification(id = "qa", userId = "owner", tripId = "trip", type = "budget")
        val repository = Proxy.newProxyInstance(NotificationRepository::class.java.classLoader, arrayOf(NotificationRepository::class.java)) { _, method, args ->
            when (method.name) {
                "getNotification" -> if (args!![1] == "qa") notice else null
                "getUserNotifications" -> flowOf(NetworkResult.Loading, NetworkResult.Success(listOf(notice)))
                "markAsRead" -> { reads.incrementAndGet(); flowOf(NetworkResult.Success(Unit)) }
                else -> error(method.name)
            }
        } as NotificationRepository
        val auth = Proxy.newProxyInstance(AuthRepository::class.java.classLoader, arrayOf(AuthRepository::class.java)) { _, method, _ ->
            check(method.name == "getCurrentUser"); User(uid = "owner")
        } as AuthRepository
        lateinit var model: NotificationViewModel
        device.runOnMainSync { model = NotificationViewModel(repository, auth) }
        try {
            device.runOnMainSync { model.fetchNotificationDetail("qa") }
            val loaded = runBlocking { withTimeout(5_000) { model.uiState.first { it.selectedNotification != null } } }
            assertEquals("trip", loaded.selectedNotification!!.tripId)
            assertFalse(loaded.isDetailLoading)
            assertEquals(1, reads.get())
            device.runOnMainSync { model.fetchNotificationDetail("missing") }
            val missing = runBlocking { withTimeout(5_000) { model.uiState.first { !it.isDetailLoading && it.detailError != null } } }
            assertNull(missing.selectedNotification)
        } finally { device.runOnMainSync { model.viewModelScope.cancel() } }
    }
}
