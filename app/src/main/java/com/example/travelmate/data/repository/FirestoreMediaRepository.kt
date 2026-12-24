package com.example.travelmate.data.repository

import com.example.travelmate.data.remote.SupabaseService
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.google.firebase.firestore.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreMediaRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: AuthRepository,
    private val storage: SupabaseService,
    private val queue: MediaUploadStore
) : MediaRepository {
    private fun trip(id: String) = firestore.collection("trips").document(id.also { require(it.isNotBlank() && '/' !in it) { "Mã chuyến đi không hợp lệ." } })
    private fun photos(id: String) = trip(id).collection("photos")
    private suspend fun uid() = auth.getCurrentUser()?.uid ?: error("Bạn cần đăng nhập lại.")
    private suspend fun member(tripId: String, writing: Boolean = false): String {
        val user = uid()
        val snapshot = firestore.collection("tripMembers").document(tripId).collection("members").document(user).get(Source.SERVER).await()
        require(snapshot.getString("status") == TripMember.STATUS_JOINED) { "Bạn không còn quyền truy cập chuyến đi này." }
        val role = snapshot.getString("role").orEmpty()
        require(!writing || role in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)) { "Bạn chỉ có quyền xem ảnh của chuyến đi này." }
        return role
    }

    override fun observeAccess(tripIds: List<String>) = callbackFlow<Map<String, String?>> {
        val user = uid()
        val roles = mutableMapOf<String, String?>()
        val registrations = tripIds.distinct().map { id ->
            firestore.collection("tripMembers").document(id).collection("members").document(user)
                .addSnapshotListener { snapshot, error ->
                    roles[id] = if (error == null && snapshot?.getString("status") == TripMember.STATUS_JOINED) snapshot.getString("role") else null
                    trySend(roles.toMap())
                }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    override suspend fun albums(): List<MediaAlbum> = coroutineScope {
        val user = uid()
        val index = firestore.collection("userTrips").document(user).collection("trips").get(Source.SERVER).await()
        val gate = Semaphore(3)
        index.documents.map { entry -> async { gate.withPermit {
            val membership = firestore.collection("tripMembers").document(entry.id).collection("members").document(user).get(Source.SERVER).await()
            if (membership.getString("status") != TripMember.STATUS_JOINED) return@withPermit null
            val value = trip(entry.id).get(Source.SERVER).await().toObject(Trip::class.java) ?: return@withPermit null
            MediaAlbum(entry.id, value.name, value.galleryUrls.firstOrNull(), value.galleryUrls.size,
                membership.getString("role") in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR))
        } } }.awaitAll().filterNotNull()
    }

    override suspend fun album(tripId: String): MediaAlbum? {
        val role = member(tripId)
        val value = trip(tripId).get(Source.SERVER).await().toObject(Trip::class.java) ?: return null
        return MediaAlbum(tripId, value.name, value.galleryUrls.firstOrNull(), value.galleryUrls.size,
            role in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR))
    }

    override suspend fun page(tripId: String, cursor: String?, knownUrls: Set<String>, limit: Int): MediaPage {
        val role = member(tripId)
        val root = trip(tripId).get(Source.SERVER).await()
        require(root.exists()) { "Chuyến đi không còn tồn tại." }
        val name = root.getString("name").orEmpty()
        val size = limit.coerceIn(1, 60)
        val legacy = (root.get("galleryUrls") as? List<*>)?.filterIsInstance<String>().orEmpty().reversed()
        if (cursor?.startsWith("legacy:") == true) {
            val offset = cursor.substringAfter(':').toIntOrNull() ?: 0
            val selected = legacy.withIndex().drop(offset).filterNot { it.value in knownUrls }.take(size)
            val items = selected.map { legacyPhoto(tripId, name, it.value) }
            if (role in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)) importLegacy(tripId, items)
            val next = selected.lastOrNull()?.index?.plus(1) ?: legacy.size
            return MediaPage(items, if (next < legacy.size) "legacy:$next" else null)
        }
        var query: Query = photos(tripId).orderBy("createdAt", Query.Direction.DESCENDING)
            .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)
        if (cursor != null) {
            val parts = cursor.split(':', limit = 3)
            require(parts.size == 3 && parts[0] == "photo")
            query = query.startAfter(parts[1].toLongOrNull(), parts[2])
        }
        val docs = query.limit(size.toLong()).get(Source.SERVER).await().documents
        val mapped = docs.mapNotNull { it.photo(tripId, name) }
        val seen = knownUrls + mapped.map { it.url }
        if (docs.size == size) {
            val last = docs.last()
            return MediaPage(mapped, "photo:" + (last.getLong("createdAt") ?: "") + ":" + last.id)
        }
        val old = legacy.withIndex().filterNot { it.value in seen }.take(size)
        val items = old.map { legacyPhoto(tripId, name, it.value) }
        if (role in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)) importLegacy(tripId, items)
        val next = old.lastOrNull()?.index?.plus(1) ?: legacy.size
        return MediaPage(mapped + items, if (next < legacy.size) "legacy:$next" else null)
    }

    private suspend fun importLegacy(tripId: String, items: List<MediaPhoto>) {
        if (items.isEmpty()) return
        firestore.runTransaction { transaction ->
            val root = transaction.get(trip(tripId))
            val linked = (root.get("galleryUrls") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val records = items.map { it to transaction.get(photos(tripId).document(it.id)) }
            records.filter { (photo, snapshot) -> !snapshot.exists() && photo.url in linked }.forEach { (photo, _) ->
                transaction.set(photos(tripId).document(photo.id), photo.map())
            }
            Unit
        }.await()
    }

    override suspend fun pendingDeletes(tripId: String): List<MediaPhoto> {
        member(tripId)
        return photos(tripId).whereEqualTo("state", "DELETE_PENDING").limit(60).get(Source.SERVER).await().documents.mapNotNull { it.photo(tripId, "") }
    }

    override suspend fun queuedUploads() = withContext(Dispatchers.IO) { queue.list(uid()) }
    override suspend fun queue(draft: MediaUploadDraft) = withContext(Dispatchers.IO) { queue.put(uid(), draft) }

    override suspend fun upload(draft: MediaUploadDraft, image: ByteArray, thumbnail: ByteArray, width: Int, height: Int): MediaPhoto {
        member(draft.tripId, true)
        require(image.isNotEmpty() && image.size <= 12 * 1024 * 1024 && thumbnail.isNotEmpty()) { "Dung lượng ảnh không hợp lệ." }
        require(draft.id.matches(Regex("[A-Za-z0-9_-]{1,100}")))
        val path = "gallery/${draft.tripId}/${draft.id}.jpg"
        val thumbnailPath = "gallery/${draft.tripId}/thumb_${draft.id}.jpg"
        val ref = photos(draft.tripId).document(draft.id)
        val user = uid()
        val existing = ref.get(Source.SERVER).await()
        if (existing.getString("state") == "READY") {
            withContext(Dispatchers.IO) { queue.remove(user, draft.id) }
            return existing.photo(draft.tripId, "") ?: error("Metadata ảnh không hợp lệ.")
        }
        val photo = MediaPhoto(draft.id, draft.tripId, url = storage.publicUrl(path), thumbnailUrl = storage.publicUrl(thumbnailPath),
            storagePath = path, thumbnailPath = thumbnailPath, uploadedBy = user, createdAt = draft.createdAt,
            fileName = draft.fileName, width = width, height = height, sizeBytes = image.size.toLong(),
            uploadedByName = auth.getCurrentUser()?.let { it.fullName ?: it.displayName })
        firestore.runTransaction { tx ->
            requireWritableTrip(tx, draft.tripId, user)
            val record = tx.get(ref)
            check(record.getString("state") != "DELETE_PENDING") { "Ảnh đang được xóa." }
            tx.set(ref, photo.map() + mapOf("state" to "UPLOADING", "uploadStartedAt" to System.currentTimeMillis()))
            Unit
        }.await()
        storage.uploadImage(path, image)
        storage.uploadImage(thumbnailPath, thumbnail)
        require(uid() == user) { "Phiên đăng nhập đã thay đổi. Hãy mở lại thư viện." }
        firestore.runTransaction { tx ->
            requireWritableTrip(tx, draft.tripId, user)
            val record = tx.get(ref)
            check(record.getString("state") == "UPLOADING" && record.getString("uploadedBy") == user) { "Ảnh đã thay đổi trên máy chủ." }
            tx.set(ref, photo.map())
            tx.update(trip(draft.tripId), "galleryUrls", FieldValue.arrayUnion(photo.url))
            Unit
        }.await()
        withContext(Dispatchers.IO) { queue.remove(user, draft.id) }
        return photo
    }

    private fun requireWritableTrip(tx: Transaction, tripId: String, uid: String) {
        val root = tx.get(trip(tripId))
        val member = tx.get(firestore.collection("tripMembers").document(tripId).collection("members").document(uid))
        check(root.exists() && root.getBoolean("deleting") != true) { "Chuyến đi đã xóa hoặc đang dọn dữ liệu." }
        check(member.getString("status") == TripMember.STATUS_JOINED &&
            member.getString("role") in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)
        ) { "Bạn không có quyền sửa album này." }
    }

    override suspend fun delete(photo: MediaPhoto): MediaDeleteResult {
        member(photo.tripId, true)
        val ref = photos(photo.tripId).document(photo.id)
        val root = trip(photo.tripId).get(Source.SERVER).await()
        require(root.exists()) { "Chuyến đi không còn tồn tại." }
        val current = ref.get(Source.SERVER).await()
        val urls = (root.get("galleryUrls") as? List<*>)?.filterIsInstance<String>().orEmpty()
        if (!current.exists() && photo.url !in urls) return MediaDeleteResult(photo, false, false)
        require(!current.exists() || current.getString("url") == photo.url) { "Ảnh đã thay đổi. Hãy tải lại." }
        ref.set(photo.map() + ("state" to "DELETE_PENDING"), SetOptions.merge()).await()
        val rootTrip = root.toObject(Trip::class.java)
        val referenced = rootTrip?.coverImageUrl == photo.url || rootTrip?.itinerary?.any { day -> day.activities.any { it.imageUrl == photo.url } } == true
        val urlsToRemove = if (referenced) listOfNotNull(photo.thumbnailUrl).filter { it != photo.url }
            else listOfNotNull(photo.url, photo.thumbnailUrl)
        if (urlsToRemove.isNotEmpty()) {
            val paths = urlsToRemove.mapNotNull(storage::pathOf)
                .filter { it.startsWith("gallery/${photo.tripId}/") || it.startsWith("trips/${photo.tripId}/") }
            storage.deleteImages(paths)
        }
        firestore.batch().apply {
            update(trip(photo.tripId), "galleryUrls", FieldValue.arrayRemove(photo.url))
            delete(ref)
        }.commit().await()
        return MediaDeleteResult(photo, referenced, photo.url in urls)
    }

    override suspend fun discardUpload(draft: MediaUploadDraft) {
        member(draft.tripId, true)
        val ref = photos(draft.tripId).document(draft.id)
        val snapshot = ref.get(Source.SERVER).await()
        if (snapshot.getString("state") != "READY") {
            storage.deleteImages(listOf("gallery/${draft.tripId}/${draft.id}.jpg", "gallery/${draft.tripId}/thumb_${draft.id}.jpg"))
            ref.delete().await()
        }
        withContext(Dispatchers.IO) { queue.remove(uid(), draft.id) }
    }

    override suspend fun caption(photo: MediaPhoto, text: String) {
        member(photo.tripId, true)
        require(text.length <= 1000) { "Chú thích tối đa 1000 ký tự." }
        val ref = photos(photo.tripId).document(photo.id)
        firestore.runTransaction { transaction ->
            val root = transaction.get(trip(photo.tripId))
            val snapshot = transaction.get(ref)
            val linked = (root.get("galleryUrls") as? List<*>)?.filterIsInstance<String>().orEmpty()
            require(root.exists() && photo.url in linked) { "Ảnh đã được xóa khỏi album. Hãy tải lại thư viện." }
            require(!snapshot.exists() || snapshot.getString("state") == "READY") { "Ảnh đang được xử lý. Hãy thử lại sau." }
            if (snapshot.exists()) transaction.update(ref, "caption", text.trim())
            else transaction.set(ref, photo.copy(caption = text.trim()).map())
            Unit
        }.await()
    }

    private fun DocumentSnapshot.photo(trip: String, name: String): MediaPhoto? {
        val url = getString("url") ?: return null
        return MediaPhoto(id, trip, name, url, getString("thumbnailUrl"), getString("storagePath"), getString("thumbnailPath"),
            getString("uploadedBy"), getLong("createdAt"), getString("fileName"), getLong("width")?.toInt(), getLong("height")?.toInt(),
            getLong("sizeBytes"), getString("caption").orEmpty(), getString("state") ?: "READY", getString("uploadedByName"))
    }
    private fun MediaPhoto.map(): Map<String, Any?> = mapOf("tripId" to tripId, "url" to url, "thumbnailUrl" to thumbnailUrl,
        "storagePath" to storagePath, "thumbnailPath" to thumbnailPath, "uploadedBy" to uploadedBy, "createdAt" to createdAt,
        "fileName" to fileName, "width" to width, "height" to height, "sizeBytes" to sizeBytes, "caption" to caption, "state" to state, "uploadedByName" to uploadedByName)
}
