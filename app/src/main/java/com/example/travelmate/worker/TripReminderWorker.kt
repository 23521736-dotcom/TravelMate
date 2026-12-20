package com.example.travelmate.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.example.travelmate.domain.model.Notification
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Best-effort in-app reminders; opening Home never creates notification documents. */
@HiltWorker
class TripReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val auth: AuthRepository,
    private val trips: TripRepository,
    private val notifications: NotificationRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withTimeout(60_000) {
            val user = auth.getCurrentUser() ?: return@withTimeout Result.success()
            val result = trips.getUserTrips(user.uid).first { it !is NetworkResult.Loading }
            if (result !is NetworkResult.Success) return@withTimeout Result.retry()
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            for (trip in result.data) {
                val first = Instant.ofEpochMilli(trip.startDate).atZone(zone).toLocalDate()
                val days = ChronoUnit.DAYS.between(today, first)
                if (days !in 1..3 || trip.endDate < trip.startDate) continue
                if (auth.getCurrentUser()?.uid != user.uid) return@withTimeout Result.success()
                val id = UUID.nameUUIDFromBytes("trip-start:${user.uid}:${trip.id}:${trip.startDate}:$today".toByteArray(Charsets.UTF_8)).toString()
                notifications.addNotificationIfAbsent(Notification(
                    id = id, userId = user.uid, title = "Chuyến đi sắp bắt đầu",
                    message = "${trip.name} sẽ bắt đầu sau $days ngày. Kiểm tra lịch trình và chỗ ở của bạn.",
                    type = "trip_start", tripId = trip.id, imageUrl = trip.coverImageUrl.takeIf { it.isNotBlank() }
                ))
            }
            Result.success()
        }
    } catch (_: TimeoutCancellationException) { Result.retry() }
    catch (e: CancellationException) { throw e }
    catch (_: Exception) { Result.retry() }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<TripReminderWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("trip-reminders", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
