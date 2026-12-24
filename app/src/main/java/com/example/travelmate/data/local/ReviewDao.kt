package com.example.travelmate.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ReviewDao {
    @Query("SELECT * FROM reviews WHERE id = :id")
    fun getReview(id: String): ReviewEntity?

    @Query("SELECT * FROM reviews WHERE destinationId = :destinationId ORDER BY createdAt DESC")
    fun getReviewsForDestination(destinationId: String): List<ReviewEntity>

    @Query("SELECT * FROM reviews WHERE userId = :userId ORDER BY createdAt DESC")
    fun getReviewsForUser(userId: String): List<ReviewEntity>

    @Query("SELECT * FROM reviews WHERE syncStatus != 'SYNCED'")
    fun getPendingSyncReviews(): List<ReviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertReview(review: ReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertReviews(reviews: List<ReviewEntity>)

    @Query("UPDATE reviews SET syncStatus = :status WHERE id = :reviewId")
    fun updateSyncStatus(reviewId: String, status: SyncStatus)

    @Query("UPDATE reviews SET imageUrls = :imageUrls, localImageUris = :localImageUris WHERE id = :reviewId")
    fun updateUploadProgress(reviewId: String, imageUrls: List<String>, localImageUris: List<String>)

    @Query("UPDATE reviews SET imageUrls = :imageUrls, localImageUris = :localImageUris, syncStatus = :status WHERE id = :reviewId")
    fun markSynced(
        reviewId: String,
        imageUrls: List<String>,
        localImageUris: List<String> = emptyList(),
        status: SyncStatus = SyncStatus.SYNCED
    )

    @Query("DELETE FROM reviews WHERE id = :reviewId")
    fun deleteReview(reviewId: String)

    @Query("DELETE FROM reviews WHERE id = :reviewId AND syncStatus = 'SYNCED'")
    fun deleteSyncedReview(reviewId: String)
}
