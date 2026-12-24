package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.*

interface MediaRepository {
    fun observeAccess(tripIds: List<String>): kotlinx.coroutines.flow.Flow<Map<String, String?>> = kotlinx.coroutines.flow.emptyFlow()
    suspend fun albums(): List<MediaAlbum>
    suspend fun album(tripId: String): MediaAlbum? = albums().find { it.tripId == tripId }
    suspend fun page(tripId: String, cursor: String?, knownUrls: Set<String>, limit: Int = 40): MediaPage
    suspend fun pendingDeletes(tripId: String): List<MediaPhoto>
    suspend fun upload(draft: MediaUploadDraft, image: ByteArray, thumbnail: ByteArray, width: Int, height: Int): MediaPhoto
    suspend fun delete(photo: MediaPhoto): MediaDeleteResult
    suspend fun caption(photo: MediaPhoto, text: String)
    suspend fun queuedUploads(): List<MediaUploadDraft>
    suspend fun queue(draft: MediaUploadDraft)
    suspend fun discardUpload(draft: MediaUploadDraft)
}
