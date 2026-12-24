package com.example.travelmate.data.remote

import com.example.travelmate.data.model.TripEditConflict
import com.example.travelmate.data.model.TripInfoPatch
import com.example.travelmate.data.model.itineraryDocuments
import com.example.travelmate.domain.model.ItineraryDay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripMember
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Firestore transactions for changes to the trip aggregate. */
@Singleton
class FirestoreTripWrites @Inject constructor(private val firestore: FirebaseFirestore) {
    private val auth get() = FirebaseAuth.getInstance()
    private val trips get() = firestore.collection("trips")

    suspend fun confirmedTrip(id: String): Trip = trips.document(id).get(Source.SERVER).await()
        .toObject(Trip::class.java)?.copy(id = id) ?: throw TripEditConflict("Chuyến đi không còn tồn tại.")
    private fun member(id: String, uid: String) =
        firestore.collection("tripMembers").document(id).collection("members").document(uid)

    private fun checkSession(uid: String) {
        check(auth.currentUser?.uid == uid) { "Phiên đăng nhập đã thay đổi." }
    }

    private fun DocumentSnapshot.editable(ownerOnly: Boolean = false): Boolean =
        getString("status") == TripMember.STATUS_JOINED &&
            (getString("role") == TripMember.ROLE_OWNER || (!ownerOnly && getString("role") == TripMember.ROLE_EDITOR))

    suspend fun create(trip: Trip, uid: String, editedFrom: Trip?) {
        checkSession(uid)
        require(trip.userId == uid)
        val profile = firestore.collection("users").document(uid).get(Source.SERVER).await()
        val owner = TripMember(
            tripId = trip.id,
            userId = uid,
            role = TripMember.ROLE_OWNER,
            status = TripMember.STATUS_JOINED,
            userName = profile.getString("fullName") ?: profile.getString("displayName") ?: "Traveler",
            userPhotoUrl = profile.getString("photoUrl")
        )
        val ref = trips.document(trip.id)
        firestore.runTransaction { tx ->
            checkSession(uid)
            val root = tx.get(ref)
            if (root.exists()) {
                if (root.getString("userId") != uid || root.getBoolean("deleting") == true) {
                    throw TripEditConflict("Chuyến đi đã thay đổi chủ hoặc đang được xóa.")
                }
                if (editedFrom != null) {
                    val current = root.toObject(Trip::class.java) ?: error("Không đọc được chuyến đi.")
                    val fields = TripInfoPatch(editedFrom, trip).against(current, (root.get("itinerary") as? List<*>).orEmpty())
                    if (fields.isNotEmpty()) tx.update(ref, fields)
                }
            } else {
                tx.set(ref, trip)
                tx.set(member(trip.id, uid), owner)
                tx.set(firestore.collection("userTrips").document(uid).collection("trips").document(trip.id),
                    mapOf("tripId" to trip.id, "joinedAt" to owner.joinedAt))
                if (trip.inviteCode.isNotBlank()) tx.set(firestore.collection("inviteCodes").document(trip.inviteCode), mapOf("tripId" to trip.id))
                if (trip.shareToken.isNotBlank()) tx.set(firestore.collection("shareTokens").document(trip.shareToken), mapOf("tripId" to trip.id))
            }
            Unit
        }.await()
    }

    suspend fun updateInfo(uid: String, before: Trip, after: Trip) {
        val patch = TripInfoPatch(before, after)
        if (patch.isEmpty) return
        update(after.id, uid, patch.changesVisibility) { root, current ->
            patch.against(current, (root.get("itinerary") as? List<*>).orEmpty())
        }
    }

    suspend fun updateCover(uid: String, tripId: String, expected: String, url: String) {
        update(tripId, uid) { _, current ->
            if (current.coverImageUrl != expected && current.coverImageUrl != url) {
                throw TripEditConflict("Ảnh bìa đã thay đổi. Hãy tải lại chuyến đi.")
            }
            mapOf("coverImageUrl" to url)
        }
    }

    suspend fun updateItinerary(tripId: String, uid: String, transform: (Trip) -> List<ItineraryDay>) {
        update(tripId, uid) { snapshot, trip ->
            val previous = (snapshot.get("itinerary") as? List<*>).orEmpty()
            mapOf("itinerary" to itineraryDocuments(transform(trip), previous))
        }
    }

    private suspend fun update(
        id: String,
        uid: String,
        ownerOnly: Boolean = false,
        fields: (DocumentSnapshot, Trip) -> Map<String, Any?>
    ) {
        checkSession(uid)
        val ref = trips.document(id)
        firestore.runTransaction { tx ->
            checkSession(uid)
            val root = tx.get(ref)
            val current = root.toObject(Trip::class.java) ?: throw TripEditConflict("Chuyến đi không còn tồn tại.")
            if (root.getBoolean("deleting") == true) throw TripEditConflict("Chuyến đi đang được xóa.")
            if (!tx.get(member(id, uid)).editable(ownerOnly)) throw TripEditConflict("Bạn không còn quyền sửa chuyến đi.")
            val patch = fields(root, current)
            if (patch.isNotEmpty()) tx.update(ref, patch)
            Unit
        }.await()
    }
}
