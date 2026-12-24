package com.example.travelmate.data.local

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import com.example.travelmate.domain.model.ItineraryDay

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    /** Account that cached this trip locally; can differ from the trip owner for shared trips. */
    @ColumnInfo(defaultValue = "''")
    val cachedForUserId: String = "",
    val userId: String,
    val name: String,
    val destination: String,
    val destinationId: String,
    val description: String,
    val startDate: Long,
    val endDate: Long,
    val durationDays: Int,
    val budgetAmount: Double,
    val budgetLevel: String,
    val currency: String,
    val status: String,
    val coverImageUrl: String,
    val galleryUrls: List<String>,
    val itinerary: List<ItineraryDay>,
    val visibility: String,
    val shareToken: String,
    val inviteCode: String,
    val createdAt: Long,
    
    // Offline Sync flags
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    @ColumnInfo(defaultValue = "''") val destinationProvince: String = "",
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    @ColumnInfo(defaultValue = "''") val mutationId: String = "",
    val mutationBase: String? = null
)
