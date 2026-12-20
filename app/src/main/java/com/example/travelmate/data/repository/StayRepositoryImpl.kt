package com.example.travelmate.data.repository

import com.example.travelmate.domain.model.Stay
import com.example.travelmate.domain.repository.StayRepository
import com.example.travelmate.util.NetworkResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await

/** Stays are persisted in Firestore directly; this feature does not require Firebase Functions. */
@Singleton
class StayRepositoryImpl @Inject constructor() : StayRepository {
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    override fun observeStays(tripId: String): Flow<NetworkResult<List<Stay>>> = request {
        val uid = requireUserId()
        requireJoinedMember(tripId, uid)
        stayCollection(tripId).get(Source.SERVER).await().documents
            .mapNotNull { document -> document.data?.toStay(document.id) }
            .sortedBy(Stay::checkInAt)
    }

    override fun saveStay(stay: Stay): Flow<NetworkResult<Stay>> = request {
        require(stay.tripId.isNotBlank() && stay.placeId.isNotBlank() && stay.placeName.isNotBlank()) {
            "Thiếu thông tin chuyến đi hoặc khách sạn."
        }
        require(stay.checkInAt > 0 && stay.checkOutAt > stay.checkInAt) { "Ngày lưu trú không hợp lệ." }
        require(stay.guests in 1..32 && stay.rooms in 1..8) { "Số khách hoặc số phòng không hợp lệ." }
        require(stay.childrenAges.all { it in 0..17 } && stay.childrenAges.size < stay.guests) { "Cần người lớn đi cùng và tuổi trẻ em hợp lệ." }

        val uid = requireUserId()
        val role = requireJoinedMember(stay.tripId, uid)
        require(role == "OWNER" || role == "EDITOR") { "Bạn chỉ có quyền xem chỗ ở của chuyến đi này." }
        val collection = stayCollection(stay.tripId)
        val reference = stay.id.takeIf(String::isNotBlank)?.let(collection::document) ?: collection.document()
        val existing = if (stay.id.isNotBlank()) reference.get(Source.SERVER).await() else null
        val oldData = existing?.data
        if (existing?.exists() == true) {
            require(oldData?.get("status") == Stay.STATUS_SHORTLIST) {
                "Chỉ có thể cập nhật chỗ ở trong shortlist."
            }
            require(oldData?.get("createdBy") == uid || role == "OWNER" || role == "EDITOR") {
                "Bạn không có quyền sửa shortlist này."
            }
        }

        val now = System.currentTimeMillis()
        val saved = stay.copy(
            id = reference.id,
            createdBy = oldData?.get("createdBy") as? String ?: uid,
            status = Stay.STATUS_SHORTLIST,
            pricePerNight = 0.0,
            totalPrice = 0.0,
            currency = "VND",
            confirmationCode = null,
            addToItinerary = false,
            addToExpenses = false,
            createdAt = (oldData?.get("createdAt") as? Number)?.toLong() ?: now,
            updatedAt = now
        )
        reference.set(saved.toFirestoreMap()).await()
        saved
    }

    override fun deleteStay(tripId: String, stayId: String): Flow<NetworkResult<Unit>> = request {
        val uid = requireUserId()
        val role = requireJoinedMember(tripId, uid)
        require(role == "OWNER" || role == "EDITOR") { "Bạn chỉ có quyền xem chỗ ở của chuyến đi này." }
        val reference = stayCollection(tripId).document(stayId)
        val snapshot = reference.get(Source.SERVER).await()
        require(snapshot.exists()) { "Không tìm thấy chỗ ở." }
        val data = snapshot.data.orEmpty()
        require(data["status"] == Stay.STATUS_SHORTLIST) { "Chỉ có thể xóa chỗ ở trong shortlist." }
        require(data["createdBy"] == uid || role == "OWNER" || role == "EDITOR") {
            "Bạn không có quyền xóa shortlist này."
        }
        reference.delete().await()
    }

    private suspend fun requireUserId(): String =
        auth.currentUser?.uid ?: error("Bạn cần đăng nhập để tiếp tục.")

    private suspend fun requireJoinedMember(tripId: String, uid: String): String {
        require(tripId.isNotBlank() && !tripId.contains('/')) { "tripId không hợp lệ." }
        val member = firestore.collection("tripMembers")
            .document(tripId)
            .collection("members")
            .document(uid)
            .get(Source.SERVER)
            .await()
        require(member.exists() && member.getString("status") == "JOINED") {
            "Bạn không thuộc chuyến đi này."
        }
        return member.getString("role") ?: "VIEWER"
    }

    private fun stayCollection(tripId: String) =
        firestore.collection("trips").document(tripId).collection("stays")

    private fun Stay.toFirestoreMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "tripId" to tripId,
        "createdBy" to createdBy,
        "placeId" to placeId,
        "placeName" to placeName,
        "placeType" to placeType,
        "address" to address,
        "phone" to phone,
        "website" to website,
        "imageUrl" to imageUrl,
        "latitude" to latitude,
        "longitude" to longitude,
        "checkInAt" to checkInAt,
        "checkOutAt" to checkOutAt,
        "guests" to guests,
        "rooms" to rooms,
        "childrenAges" to childrenAges,
        "pricePerNight" to pricePerNight,
        "totalPrice" to totalPrice,
        "currency" to currency,
        "status" to status,
        "confirmationCode" to confirmationCode,
        "notes" to notes,
        "addToItinerary" to addToItinerary,
        "addToExpenses" to addToExpenses,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt
    )

    private fun Map<String, Any?>.toStay(id: String): Stay {
        fun number(field: String, default: Double = 0.0) = (this[field] as? Number)?.toDouble() ?: default
        return Stay(
            id = id,
            tripId = this["tripId"] as? String ?: "",
            createdBy = this["createdBy"] as? String ?: "",
            placeId = this["placeId"] as? String ?: "",
            placeName = this["placeName"] as? String ?: "",
            placeType = this["placeType"] as? String ?: "Hotel",
            address = this["address"] as? String ?: "",
            phone = this["phone"] as? String,
            website = this["website"] as? String,
            imageUrl = this["imageUrl"] as? String,
            latitude = (this["latitude"] as? Number)?.toDouble(),
            longitude = (this["longitude"] as? Number)?.toDouble(),
            checkInAt = number("checkInAt").toLong(),
            checkOutAt = number("checkOutAt").toLong(),
            guests = number("guests", 2.0).toInt(),
            rooms = number("rooms", 1.0).toInt(),
            childrenAges = (this["childrenAges"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty(),
            pricePerNight = number("pricePerNight"),
            totalPrice = number("totalPrice"),
            currency = this["currency"] as? String ?: "VND",
            status = this["status"] as? String ?: Stay.STATUS_SHORTLIST,
            confirmationCode = this["confirmationCode"] as? String,
            notes = this["notes"] as? String,
            addToItinerary = this["addToItinerary"] as? Boolean ?: false,
            addToExpenses = this["addToExpenses"] as? Boolean ?: false,
            createdAt = number("createdAt", System.currentTimeMillis().toDouble()).toLong(),
            updatedAt = number("updatedAt", System.currentTimeMillis().toDouble()).toLong()
        )
    }

    private fun <T> request(block: suspend () -> T): Flow<NetworkResult<T>> = flow {
        emit(NetworkResult.Loading)
        try {
            emit(NetworkResult.Success(block()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emit(NetworkResult.Error(error.message ?: "Không thể tải dữ liệu chỗ ở.", error))
        }
    }.flowOn(Dispatchers.IO)
}
