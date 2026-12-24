package com.example.travelmate.domain.repository

data class PendingSyncItem(val id: String, val title: String, val kind: String, val action: String)
data class SyncOverview(val pending: List<PendingSyncItem> = emptyList(), val workerState: String = "", val pendingPhotos: Int = 0)
interface SyncStatusRepository {
    suspend fun overview(): SyncOverview
    fun retry()
    suspend fun discardConflict(item: PendingSyncItem)
}
