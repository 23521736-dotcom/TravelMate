package com.example.travelmate.domain.model

/** Firestore document at trips/{tripId}/stays/{stayId}. No local/offline cache is used. */
data class Stay(
    val id: String = "",
    val tripId: String = "",
    val createdBy: String = "",
    val placeId: String = "",
    val placeName: String = "",
    val placeType: String = "",
    val address: String = "",
    val phone: String? = null,
    val website: String? = null,
    val imageUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val checkInAt: Long = 0L,
    val checkOutAt: Long = 0L,
    val guests: Int = 2,
    val rooms: Int = 1,
    val childrenAges: List<Int> = emptyList(),
    val pricePerNight: Double = 0.0,
    val totalPrice: Double = 0.0,
    val currency: String = "VND",
    val status: String = STATUS_SHORTLIST,
    val confirmationCode: String? = null,
    val notes: String? = null,
    val addToItinerary: Boolean = false,
    val addToExpenses: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_SHORTLIST = "shortlist"
        const val STATUS_BOOKED = "booked"
    }
}
