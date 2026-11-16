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

    @Query("SELECT * FROM trips WHERE id = :tripId AND syncStatus != 'PENDING_DELETE' LIMIT 1")
    fun observeTripById(tripId: String): Flow<TripEntity?>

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

    @Query("DELETE FROM trips WHERE id = :tripId")
    fun deleteTrip(tripId: String)

    @Query("DELETE FROM trips WHERE cachedForUserId = :userId AND syncStatus = 'SYNCED'")
    fun deleteSyncedTripsForUser(userId: String)

    @Query("DELETE FROM trips WHERE cachedForUserId = :userId AND syncStatus = 'SYNCED' AND id NOT IN (:tripIds)")
    fun deleteSyncedTripsForUserExcept(userId: String, tripIds: List<String>)

    /** Remote snapshots may refresh synced cache rows, but may never overwrite local mutations. */
    @Transaction
    fun reconcileRemoteTrips(userId: String, remoteTrips: List<TripEntity>) {
        remoteTrips.forEach { remoteTrip ->
            val existing = getTripById(remoteTrip.id)
            if (existing == null || existing.syncStatus == SyncStatus.SYNCED) {
                insertTrip(remoteTrip.copy(cachedForUserId = userId, syncStatus = SyncStatus.SYNCED))
            }
        }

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
                    cachedForUserId = existing?.cachedForUserId ?: remoteTrip.cachedForUserId,
                    syncStatus = SyncStatus.SYNCED
                )
            )
        }
    }
}
