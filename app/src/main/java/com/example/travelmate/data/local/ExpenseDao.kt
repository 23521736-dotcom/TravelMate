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

    @Query("SELECT * FROM expenses WHERE tripId = :tripId AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC")
    fun observeExpensesForTrip(tripId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE userId = :userId AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC")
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

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    fun deleteExpense(expenseId: String)

    @Query("DELETE FROM expenses WHERE tripId = :tripId AND syncStatus = 'SYNCED'")
    fun deleteSyncedExpensesForTrip(tripId: String)

    @Query("DELETE FROM expenses WHERE tripId = :tripId AND syncStatus = 'SYNCED' AND id NOT IN (:expenseIds)")
    fun deleteSyncedExpensesForTripExcept(tripId: String, expenseIds: List<String>)

    @Query("DELETE FROM expenses WHERE userId = :userId AND syncStatus = 'SYNCED'")
    fun deleteSyncedExpensesForUser(userId: String)

    @Query("DELETE FROM expenses WHERE userId = :userId AND syncStatus = 'SYNCED' AND id NOT IN (:expenseIds)")
    fun deleteSyncedExpensesForUserExcept(userId: String, expenseIds: List<String>)

    /** Remote snapshots update cache, while queued local changes always win. */
    @Transaction
    fun reconcileRemoteExpensesForTrip(tripId: String, remoteExpenses: List<ExpenseEntity>) {
        reconcileRemoteExpenses(remoteExpenses)
        val remoteIds = remoteExpenses.map { it.id }
        if (remoteIds.isEmpty()) deleteSyncedExpensesForTrip(tripId)
        else deleteSyncedExpensesForTripExcept(tripId, remoteIds)
    }

    @Transaction
    fun reconcileRemoteExpensesForUser(userId: String, remoteExpenses: List<ExpenseEntity>) {
        reconcileRemoteExpenses(remoteExpenses)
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
