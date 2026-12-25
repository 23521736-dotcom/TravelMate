package com.example.travelmate.data.remote

import com.example.travelmate.domain.model.Notification
import com.example.travelmate.domain.model.TripMember
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class FirestoreTripMembership @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun trip(id: String) = firestore.collection("trips").document(id)
    private fun member(id: String, uid: String) = firestore.collection("tripMembers").document(id).collection("members").document(uid)
    private fun index(id: String, uid: String) = firestore.collection("userTrips").document(uid).collection("trips").document(id)
    private fun notice(uid: String) = firestore.collection("notifications").document(uid).collection("items").document()

    suspend fun changeRole(id: String, uid: String, targetUid: String, role: String) {
        require(role in listOf(TripMember.ROLE_VIEWER, TripMember.ROLE_EDITOR) && uid != targetUid) {
            "Vai trò chủ chuyến phải được chuyển bằng chức năng chuyển quyền."
        }
        val notification = notice(targetUid)
        firestore.runTransaction { tx ->
            val root = requireOwner(tx, id, uid)
            val target = member(id, targetUid)
            val current = tx.get(target)
            requireJoinedNonOwner(current)
            if (current.getString("role") != role) {
                val label = if (role == TripMember.ROLE_EDITOR) "người chỉnh sửa" else "người xem"
                tx.update(target, "role", role)
                tx.set(notification, Notification(
                    id = notification.id, userId = targetUid, tripId = id, type = "role_change",
                    title = "Vai trò trong chuyến đã thay đổi",
                    message = "Bạn là $label trong chuyến ${root.getString("name").orEmpty()}."
                ))
            }
            Unit
        }.await()
    }

    suspend fun transfer(id: String, uid: String, newOwner: String) {
        require(newOwner != uid)
        val notification = notice(newOwner)
        firestore.runTransaction { tx ->
            val root = requireOwner(tx, id, uid)
            val target = member(id, newOwner)
            requireJoinedNonOwner(tx.get(target))
            tx.update(member(id, uid), "role", TripMember.ROLE_EDITOR)
            tx.update(target, "role", TripMember.ROLE_OWNER)
            tx.update(trip(id), "userId", newOwner)
            tx.set(notification, Notification(
                id = notification.id, userId = newOwner, tripId = id, type = "role_change",
                title = "Bạn là chủ chuyến mới",
                message = "Bạn đã được chuyển quyền quản lý chuyến ${root.getString("name").orEmpty()}."
            ))
            Unit
        }.await()
    }

    suspend fun remove(id: String, uid: String, targetUid: String) {
        require(targetUid != uid) { "Chủ chuyến cần chuyển quyền trước khi rời nhóm." }
        firestore.runTransaction { tx ->
            requireOwner(tx, id, uid)
            removeMembership(tx, id, targetUid)
        }.await()
    }

    suspend fun leaveAsMember(id: String, uid: String) {
        firestore.runTransaction { tx ->
            checkSession(uid)
            removeMembership(tx, id, uid)
        }.await()
    }

    suspend fun join(collection: String, code: String, uid: String, name: String, photo: String?): String {
        require(code.isNotBlank() && '/' !in code && code.length <= 100) { "Mã mời không hợp lệ." }
        val invitation = firestore.collection(collection).document(code)
        return firestore.runTransaction { tx ->
            checkSession(uid)
            val entry = tx.get(invitation)
            val id = entry.getString("tripId") ?: error("Mã mời không còn hiệu lực.")
            check(entry.getBoolean("disabled") != true) { "Chuyến đi đang được xóa." }
            val target = member(id, uid)
            val current = tx.get(target)
            val joinedAt = current.getLong("joinedAt") ?: System.currentTimeMillis()
            if (current.getString("status") != TripMember.STATUS_JOINED) {
                tx.set(target, mapOf(
                    "userId" to uid, "tripId" to id, "role" to TripMember.ROLE_VIEWER, "status" to TripMember.STATUS_JOINED,
                    "userName" to name, "userPhotoUrl" to photo, "joinedAt" to joinedAt,
                    "invitationCollection" to collection, "invitationCode" to code
                ))
            }
            tx.set(index(id, uid), mapOf("tripId" to id, "joinedAt" to joinedAt))
            id
        }.await()
    }

    private fun requireOwner(tx: Transaction, id: String, uid: String): DocumentSnapshot {
        checkSession(uid)
        val root = tx.get(trip(id))
        val owner = tx.get(member(id, uid))
        check(root.getString("userId") == uid && root.getBoolean("deleting") != true &&
            owner.getString("role") == TripMember.ROLE_OWNER && owner.getString("status") == TripMember.STATUS_JOINED
        ) { "Chỉ chủ chuyến hiện tại được thực hiện thao tác này." }
        return root
    }

    private fun requireJoinedNonOwner(snapshot: DocumentSnapshot) {
        check(snapshot.getString("status") == TripMember.STATUS_JOINED && snapshot.getString("role") != TripMember.ROLE_OWNER) {
            "Thành viên đã thay đổi hoặc rời chuyến."
        }
    }

    private fun removeMembership(tx: Transaction, id: String, uid: String) {
        val target = member(id, uid)
        val snapshot = tx.get(target)
        check(snapshot.getString("role") != TripMember.ROLE_OWNER) { "Chủ chuyến cần chuyển quyền trước khi rời nhóm." }
        if (snapshot.exists()) tx.delete(target)
        tx.delete(index(id, uid))
    }

    private fun checkSession(uid: String) {
        check(auth.currentUser?.uid == uid) { "Phiên đăng nhập đã thay đổi." }
    }
}
