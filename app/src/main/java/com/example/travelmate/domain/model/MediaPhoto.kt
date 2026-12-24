package com.example.travelmate.domain.model

/** Gallery metadata is optional for legacy URLs; unknown dates and uploaders remain unknown. */
data class MediaPhoto(
    val id: String,
    val tripId: String,
    val tripName: String = "",
    val url: String,
    val thumbnailUrl: String? = null,
    val storagePath: String? = null,
    val thumbnailPath: String? = null,
    val uploadedBy: String? = null,
    val createdAt: Long? = null,
    val fileName: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long? = null,
    val caption: String = "",
    val state: String = "READY",
    val uploadedByName: String? = null
) { val key: String get() = "$tripId/$id" }

data class MediaAlbum(val tripId: String, val name: String, val coverUrl: String?, val photoCount: Int, val canEdit: Boolean)
data class MediaPage(val photos: List<MediaPhoto>, val next: String?)
data class MediaUploadDraft(val id: String, val tripId: String, val uri: String, val fileName: String, val createdAt: Long)
data class MediaDeleteResult(val photo: MediaPhoto, val keptReferencedFile: Boolean, val removedFromAlbum: Boolean = true)

fun legacyPhoto(tripId: String, tripName: String, url: String) = MediaPhoto(
    id = "legacy_" + java.util.UUID.nameUUIDFromBytes("$tripId:$url".toByteArray()).toString(),
    tripId = tripId, tripName = tripName, url = url)

/** Known uploads are ordered first; legacy photos never acquire an invented capture date. */
fun sortMedia(photos: List<MediaPhoto>): List<MediaPhoto> = photos.distinctBy { it.tripId to it.url }
    .sortedWith(compareByDescending<MediaPhoto> { it.createdAt ?: Long.MIN_VALUE }.thenBy { it.tripId }.thenBy { it.id })
