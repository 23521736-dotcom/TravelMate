package com.example.travelmate.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY date DESC")
    fun getExpensesForTrip(tripId: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE tripId = :tripId AND cachedForUserId = :uid AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC")
    fun observeExpensesForTrip(tripId: String, uid: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE userId = :userId AND syncStatus != 'PENDING_DELETE' AND (syncStatus = 'SYNCED' OR pendingActorUid = :userId OR pendingActorUid = '') ORDER BY date DESC")
    fun observeExpensesForUser(userId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :expenseId")
    fun getExpenseById(expenseId: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE syncStatus != 'SYNCED'")
    fun getPendingSyncExpenses(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertExpenses(expenses: List<ExpenseEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertExpensesIfAbsent(expenses: List<ExpenseEntity>)

    @Query("UPDATE expenses SET syncStatus = :status WHERE id = :expenseId")
    fun updateSyncStatus(expenseId: String, status: SyncStatus)

    @Query("UPDATE expenses SET syncStatus = :status WHERE id = :id AND mutationId = :mutationId")
    fun finishMutation(id: String, mutationId: String, status: SyncStatus)

    @Query("DELETE FROM expenses WHERE id = :id AND mutationId = :mutationId AND syncStatus = 'PENDING_DELETE'")
    fun finishDeletion(id: String, mutationId: String)

    @Transaction
    fun confirmSavedExpense(sent: ExpenseEntity, confirmed: ExpenseEntity, savedDraft: String) {
        val current = getExpenseById(sent.id) ?: return
        if (current.pendingActorUid != sent.pendingActorUid) return
        if (current.mutationId == sent.mutationId) {
            insertExpense(confirmed)
        } else if (current.syncStatus in listOf(SyncStatus.PENDING_CREATE, SyncStatus.PENDING_UPDATE)) {
            insertExpense(current.copy(syncStatus = SyncStatus.PENDING_UPDATE, mutationBase = savedDraft))
        }
    }

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    fun deleteExpense(expenseId: String)

    @Query("DELETE FROM expenses WHERE tripId = :tripId")
    fun deleteExpensesWithTrip(tripId: String)

    @Query("DELETE FROM expenses WHERE id = :id AND syncStatus = 'CONFLICT' AND (pendingActorUid = :uid OR (pendingActorUid = '' AND userId = :uid))")
    fun discardConflict(id: String, uid: String): Int

    @Query("DELETE FROM expenses WHERE tripId = :tripId AND cachedForUserId = :uid AND syncStatus = 'SYNCED'")
    fun deleteSyncedExpensesForTrip(tripId: String, uid: String)

    @Query("DELETE FROM expenses WHERE tripId = :tripId AND cachedForUserId = :uid AND syncStatus = 'SYNCED' AND id NOT IN (:expenseIds)")
    fun deleteSyncedExpensesForTripExcept(tripId: String, uid: String, expenseIds: List<String>)

    @Query("DELETE FROM expenses WHERE userId = :userId AND syncStatus = 'SYNCED'")
    fun deleteSyncedExpensesForUser(userId: String)

    @Query("DELETE FROM expenses WHERE userId = :userId AND syncStatus = 'SYNCED' AND id NOT IN (:expenseIds)")
    fun deleteSyncedExpensesForUserExcept(userId: String, expenseIds: List<String>)

    /** Remote snapshots update cache, while queued local changes always win. */
    @Transaction
    fun reconcileRemoteExpensesForTrip(tripId: String, remoteExpenses: List<ExpenseEntity>, complete: Boolean = true, uid: String = "") {
        reconcileRemoteExpenses(remoteExpenses)
        if (!complete) return
        val remoteIds = remoteExpenses.map { it.id }
        if (remoteIds.isEmpty()) deleteSyncedExpensesForTrip(tripId, uid)
        else deleteSyncedExpensesForTripExcept(tripId, uid, remoteIds)
    }

    @Transaction
    fun reconcileRemoteExpensesForUser(userId: String, remoteExpenses: List<ExpenseEntity>, complete: Boolean = true) {
        reconcileRemoteExpenses(remoteExpenses)
        if (!complete) return
        val remoteIds = remoteExpenses.map { it.id }
        if (remoteIds.isEmpty()) deleteSyncedExpensesForUser(userId)
        else deleteSyncedExpensesForUserExcept(userId, remoteIds)
    }

    @Transaction
    fun reconcileRemoteExpenses(remoteExpenses: List<ExpenseEntity>) {
        remoteExpenses.forEach { remoteExpense ->
            val existing = getExpenseById(remoteExpense.id)
            if (existing == null || existing.syncStatus == SyncStatus.SYNCED) {
                insertExpense(remoteExpense.copy(syncStatus = SyncStatus.SYNCED))
            }
        }
    }
}
