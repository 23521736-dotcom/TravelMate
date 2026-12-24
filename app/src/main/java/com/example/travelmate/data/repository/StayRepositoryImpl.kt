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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await

/** Stays are persisted in Firestore directly; this feature does not require Firebase Functions. */
@Singleton
class StayRepositoryImpl @Inject constructor() : StayRepository {
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    override fun observeStays(tripId: String): Flow<NetworkResult<List<Stay>>> = callbackFlow {
        trySend(NetworkResult.Loading)
        try {
            requireJoinedMember(tripId, requireUserId())
            val listener = stayCollection(tripId).addSnapshotListener { snapshot, error ->
                if (error != null) trySend(NetworkResult.Error("Chưa tải được chỗ ở. Vui lòng thử lại.", error))
                else try {
                    trySend(NetworkResult.Success(snapshot?.documents.orEmpty().mapNotNull { it.data?.toStay(it.id) }.sortedBy(Stay::checkInAt)))
                } catch (e: Exception) { trySend(NetworkResult.Error("Dữ liệu chỗ ở không hợp lệ.", e)) }
            }
            awaitClose { listener.remove() }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { trySend(NetworkResult.Error(e.message ?: "Không tải được chỗ ở.", e)); close() }
    }.flowOn(Dispatchers.IO)

    override fun saveStay(stay: Stay): Flow<NetworkResult<Stay>> = request {
        require(stay.tripId.isNotBlank() && stay.placeId.isNotBlank() && stay.placeName.isNotBlank()) {
            "Thiếu thông tin chuyến đi hoặc khách sạn."
        }
        require(stay.checkInAt > 0 && stay.checkOutAt > stay.checkInAt) { "Ngày lưu trú không hợp lệ." }
        require(stay.guests in 1..32 && stay.rooms in 1..8) { "Số khách hoặc số phòng không hợp lệ." }
        require(stay.childrenAges.all { it in 0..17 } && stay.childrenAges.size < stay.guests) { "Cần người lớn đi cùng và tuổi trẻ em hợp lệ." }

        val uid = requireUserId()
        val creating = stay.id.isBlank()
        val stableKey = listOf(stay.placeId, stay.checkInAt, stay.checkOutAt, stay.guests, stay.rooms, stay.childrenAges).joinToString("|")
        val id = stay.id.ifBlank { "shortlist_" + java.util.UUID.nameUUIDFromBytes(stableKey.toByteArray(Charsets.UTF_8)) }
        val reference = stayCollection(stay.tripId).document(id)
        firestore.runTransaction { tx ->
            requireEditableStay(tx, stay.tripId, uid)
            val previous = tx.get(reference).data?.toStay(id)
            if (creating && previous != null) return@runTransaction previous
            if (!creating) {
                require(previous != null) { "Chỗ ở đã bị xóa. Hãy tải lại danh sách." }
                require(previous.status == Stay.STATUS_SHORTLIST && previous.updatedAt == stay.updatedAt) {
                    "Chỗ ở đã thay đổi. Hãy mở lại thông tin mới nhất."
                }
            }
            val now = System.currentTimeMillis()
            val saved = (previous ?: stay).copy(
                id = id, createdBy = previous?.createdBy ?: uid,
                checkInAt = stay.checkInAt, checkOutAt = stay.checkOutAt,
                guests = stay.guests, rooms = stay.rooms, notes = stay.notes,
                status = Stay.STATUS_SHORTLIST, createdAt = previous?.createdAt ?: now, updatedAt = now
            )
            if (creating) tx.set(reference, saved.toFirestoreMap())
            else tx.update(reference, mapOf(
                "checkInAt" to saved.checkInAt, "checkOutAt" to saved.checkOutAt,
                "guests" to saved.guests, "rooms" to saved.rooms, "notes" to saved.notes,
                "updatedAt" to saved.updatedAt
            ))
            saved
        }.await()
    }

    override fun deleteStay(tripId: String, stayId: String): Flow<NetworkResult<Unit>> = request {
        val uid = requireUserId()
        val reference = stayCollection(tripId).document(stayId)
        firestore.runTransaction { tx ->
            requireEditableStay(tx, tripId, uid)
            val snapshot = tx.get(reference)
            if (snapshot.exists()) {
                require(snapshot.getString("status") == Stay.STATUS_SHORTLIST) { "Chỉ xóa được lựa chọn trong shortlist." }
                tx.delete(reference)
            }
            Unit
        }.await()
    }

    private fun requireEditableStay(tx: com.google.firebase.firestore.Transaction, tripId: String, uid: String) {
        val root = tx.get(firestore.collection("trips").document(tripId))
        val member = tx.get(firestore.collection("tripMembers").document(tripId).collection("members").document(uid))
        check(root.exists() && root.getBoolean("deleting") != true) { "Chuyến đi đã xóa hoặc đang dọn dữ liệu." }
        check(member.getString("status") == "JOINED" && member.getString("role") in listOf("OWNER", "EDITOR")) {
            "Bạn chỉ có quyền xem chỗ ở của chuyến đi này."
        }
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
