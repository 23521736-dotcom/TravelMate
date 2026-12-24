package com.example.travelmate.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trips")
    fun getAllTrips(): List<TripEntity>

    @Query("SELECT * FROM trips WHERE cachedForUserId = :userId AND syncStatus != 'PENDING_DELETE' ORDER BY createdAt DESC")
    fun getTripsForUser(userId: String): List<TripEntity>

    @Query("SELECT * FROM trips WHERE cachedForUserId = :userId AND syncStatus != 'PENDING_DELETE' ORDER BY createdAt DESC")
    fun observeTripsForUser(userId: String): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :tripId AND cachedForUserId = :uid AND syncStatus != 'PENDING_DELETE' LIMIT 1")
    fun observeTripById(tripId: String, uid: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE id = :tripId")
    fun getTripById(tripId: String): TripEntity?

    @Query("SELECT * FROM trips WHERE syncStatus != 'SYNCED'")
    fun getPendingSyncTrips(): List<TripEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertTrip(trip: TripEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertTrips(trips: List<TripEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertTripsIfAbsent(trips: List<TripEntity>)

    @Query("UPDATE trips SET syncStatus = :status WHERE id = :tripId")
    fun updateSyncStatus(tripId: String, status: SyncStatus)

    @Query("UPDATE trips SET syncStatus = :status WHERE id = :id AND mutationId = :mutationId")
    fun finishMutation(id: String, mutationId: String, status: SyncStatus)

    @Query("DELETE FROM trips WHERE id = :id AND mutationId = :mutationId AND syncStatus = 'PENDING_DELETE'")
    fun finishDeletion(id: String, mutationId: String)

    @Transaction
    fun confirmSavedTrip(sent: TripEntity, server: TripEntity, savedDraft: String) {
        val current = getTripById(sent.id) ?: return
        if (current.cachedForUserId != sent.cachedForUserId) return
        if (current.mutationId == sent.mutationId) {
            insertTrip(server)
        } else if (current.syncStatus in listOf(SyncStatus.PENDING_UPDATE, SyncStatus.PENDING_CREATE)) {
            insertTrip(current.copy(syncStatus = SyncStatus.PENDING_UPDATE, mutationBase = savedDraft))
        }
    }

    @Query("DELETE FROM trips WHERE id = :tripId")
    fun deleteTrip(tripId: String)

    @Query("DELETE FROM trips WHERE id = :id AND syncStatus = 'CONFLICT' AND cachedForUserId = :uid")
    fun discardConflict(id: String, uid: String): Int

    @Query("DELETE FROM trips WHERE cachedForUserId = :userId AND syncStatus = 'SYNCED'")
    fun deleteSyncedTripsForUser(userId: String)

    @Query("DELETE FROM trips WHERE cachedForUserId = :userId AND syncStatus = 'SYNCED' AND id NOT IN (:tripIds)")
    fun deleteSyncedTripsForUserExcept(userId: String, tripIds: List<String>)

    /** Remote snapshots may refresh synced cache rows, but may never overwrite local mutations. */
    @Transaction
    fun reconcileRemoteTrips(userId: String, remoteTrips: List<TripEntity>, complete: Boolean = true) {
        remoteTrips.forEach { remoteTrip ->
            val existing = getTripById(remoteTrip.id)
            if (existing == null || existing.syncStatus == SyncStatus.SYNCED) {
                insertTrip(remoteTrip.copy(cachedForUserId = userId, syncStatus = SyncStatus.SYNCED))
            }
        }

        if (!complete) return
        val remoteIds = remoteTrips.map { it.id }
        if (remoteIds.isEmpty()) {
            deleteSyncedTripsForUser(userId)
        } else {
            deleteSyncedTripsForUserExcept(userId, remoteIds)
        }
    }

    /** Detail snapshots preserve the cached account scope of an existing row. */
    @Transaction
    fun cacheRemoteTrip(remoteTrip: TripEntity) {
        val existing = getTripById(remoteTrip.id)
        if (existing == null || existing.syncStatus == SyncStatus.SYNCED) {
            insertTrip(
                remoteTrip.copy(
                    cachedForUserId = remoteTrip.cachedForUserId,
                    syncStatus = SyncStatus.SYNCED
                )
            )
        }
    }
}
