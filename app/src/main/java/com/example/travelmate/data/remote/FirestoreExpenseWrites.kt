package com.example.travelmate.data.remote

import com.example.travelmate.data.local.SyncStatus
import com.example.travelmate.data.model.TripEditConflict
import com.example.travelmate.domain.model.Expense
import com.example.travelmate.domain.model.TripMember
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class FirestoreExpenseWrites @Inject constructor(private val firestore: FirebaseFirestore) {
    suspend fun confirmedExpense(id: String): Expense = firestore.collection("expenses").document(id).get(Source.SERVER).await()
        .toObject(Expense::class.java)?.copy(id = id) ?: throw TripEditConflict("Khoản chi đã bị xóa.")

    suspend fun apply(expense: Expense, action: SyncStatus, actorUid: String, baseline: Expense?) {
        val ref = firestore.collection("expenses").document(expense.id)
        firestore.runTransaction { tx ->
            check(FirebaseAuth.getInstance().currentUser?.uid == actorUid) { "Phiên đăng nhập đã thay đổi." }
            val snapshot = tx.get(ref)
            val current = snapshot.toObject(Expense::class.java)
            if (action == SyncStatus.PENDING_DELETE && current == null) return@runTransaction Unit
            if (action == SyncStatus.PENDING_UPDATE && current == null) throw TripEditConflict("Khoản chi đã bị xóa.")
            if (current != null && (current.userId != expense.userId || current.tripId != expense.tripId)) {
                throw TripEditConflict("Tác giả hoặc chuyến đi của khoản chi đã thay đổi.")
            }
            val tripId = current?.tripId ?: expense.tripId
            if (tripId.isBlank() || tripId == "global") {
                if (actorUid != expense.userId) throw TripEditConflict("Khoản chi cá nhân thuộc tài khoản khác.")
            } else {
                val trip = tx.get(firestore.collection("trips").document(tripId))
                val membership = tx.get(firestore.collection("tripMembers").document(tripId).collection("members").document(actorUid))
                if (!trip.exists() || trip.getBoolean("deleting") == true) throw TripEditConflict("Chuyến đi đã xóa hoặc đang dọn dữ liệu.")
                if (membership.getString("status") != TripMember.STATUS_JOINED ||
                    membership.getString("role") !in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)) {
                    throw TripEditConflict("Bạn không còn quyền sửa chi tiêu trong chuyến này.")
                }
            }
            when {
                action == SyncStatus.PENDING_DELETE -> tx.delete(ref)
                current == null -> tx.set(ref, expense)
                baseline == null && action == SyncStatus.PENDING_CREATE -> Unit
                baseline == null -> throw TripEditConflict("Bản sửa cũ không có dữ liệu đối chiếu.")
                else -> {
                    val before = editableFields(baseline)
                    val server = editableFields(current)
                    val changes = editableFields(expense).filter { (key, value) -> before[key] != value && server[key] != value }
                    if (changes.keys.any { server[it] != before[it] }) throw TripEditConflict("Khoản chi vừa được sửa ở nơi khác.")
                    if (changes.isNotEmpty()) tx.update(ref, changes)
                }
            }
            Unit
        }.await()
    }

    private fun editableFields(expense: Expense) = mapOf(
        "amount" to expense.amount,
        "currency" to expense.currency,
        "category" to expense.category,
        "description" to expense.description,
        "date" to expense.date
    )
}
