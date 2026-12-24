package com.example.travelmate.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.MediaRepository
import com.example.travelmate.util.ImageCompressor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import javax.inject.Inject

data class PhotoLibraryState(
    val albums: List<MediaAlbum> = emptyList(), val photos: List<MediaPhoto> = emptyList(),
    val scopeTripId: String? = null, val loading: Boolean = false, val loadingMore: Boolean = false,
    val more: Boolean = false, val operation: Boolean = false, val progress: String = "",
    val error: String? = null, val message: String? = null,
    val uploads: List<MediaUploadDraft> = emptyList(), val pendingDeletes: List<MediaPhoto> = emptyList()
) { fun canEdit(photo: MediaPhoto) = albums.any { it.tripId == photo.tripId && it.canEdit } }

@HiltViewModel
class PhotoLibraryViewModel @Inject constructor(private val repository: MediaRepository) : ViewModel() {
    private val state = MutableStateFlow(PhotoLibraryState())
    val uiState = state.asStateFlow()
    private var readJob: Job? = null
    private var accessJob: Job? = null
    private val cursors = mutableMapOf<String, String?>()
    private val visited = mutableSetOf<String>()
    private var generation = 0
    private var opened = false

    fun open(tripId: String?, force: Boolean = false) {
        if (opened && state.value.scopeTripId == tripId && !force) return
        opened = true
        readJob?.cancel()
        accessJob?.cancel()
        val token = ++generation
        cursors.clear(); visited.clear()
        state.update { it.copy(scopeTripId = tripId, loading = true, loadingMore = false, more = false, photos = emptyList(), pendingDeletes = emptyList(), error = null) }
        readJob = viewModelScope.launch {
            try {
                val albums = withTimeout(35_000) { if (tripId == null) repository.albums() else listOfNotNull(repository.album(tripId)) }
                val uploads = repository.queuedUploads()
                state.update { it.copy(albums = albums, uploads = uploads) }
                accessJob = viewModelScope.launch {
                    repository.observeAccess(albums.map { it.tripId }).catch { error -> state.update { it.copy(error = error.message ?: "Chưa kiểm tra được quyền album.") } }.collect { roles ->
                        if (generation != token) return@collect
                        state.update { current ->
                            val allowed = albums.filter { !roles.containsKey(it.tripId) || roles[it.tripId] != null }
                                .map { a -> if (roles.containsKey(a.tripId)) a.copy(canEdit = roles[a.tripId] in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)) else a }
                            val ids = allowed.map { it.tripId }.toSet()
                            current.copy(albums = allowed, photos = current.photos.filter { it.tripId in ids },
                                error = if (current.scopeTripId != null && current.scopeTripId !in ids) "Bạn không còn quyền xem album này." else current.error)
                        }
                    }
                }
                require(tripId == null || albums.any { it.tripId == tripId }) { "Chuyến đi không còn trong thư viện của bạn." }
                withTimeout(35_000) { readPages(token) }
            } catch (e: TimeoutCancellationException) {
                if (generation == token) state.update { it.copy(error = "Kết nối chậm. Chưa tải xong thư viện, bạn có thể thử lại.") }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (generation == token) state.update { it.copy(error = e.message ?: "Chưa tải được thư viện ảnh.") } }
            finally { if (generation == token) state.update { it.copy(loading = false, loadingMore = false) } }
        }
    }

    fun loadMore() {
        if (state.value.loading || state.value.loadingMore || !state.value.more) return
        val token = generation
        state.update { it.copy(loadingMore = true, error = null) }
        readJob = viewModelScope.launch {
            try { withTimeout(35_000) { readPages(token) } }
            catch (e: TimeoutCancellationException) { state.update { it.copy(error = "Chưa tải xong trang ảnh. Vui lòng thử lại.") } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Chưa tải được trang ảnh tiếp theo.") } }
            finally { if (generation == token) state.update { it.copy(loadingMore = false) } }
        }
    }

    private suspend fun readPages(token: Int) = coroutineScope {
        val snapshot = state.value
        val remaining = snapshot.albums.filter { snapshot.scopeTripId == null || it.tripId == snapshot.scopeTripId }
            .filter { it.tripId !in visited || cursors[it.tripId] != null }
        val albums = remaining.sortedBy { if (it.tripId in visited) 1 else 0 }.take(3)
        val gate = Semaphore(3)
        val pages = albums.map { album -> async { gate.withPermit {
            runCatching {
                val pending = if (album.tripId !in visited && album.canEdit) repository.pendingDeletes(album.tripId) else emptyList()
                val known = (snapshot.photos + snapshot.pendingDeletes + pending).filter { it.tripId == album.tripId }.map { it.url }.toSet()
                Triple(album, repository.page(album.tripId, cursors[album.tripId], known), pending)
            }.onFailure { if (it is CancellationException) throw it }
        } } }.awaitAll()
        if (generation != token) return@coroutineScope
        val additions = mutableListOf<MediaPhoto>()
        val pending = snapshot.pendingDeletes.toMutableList()
        val errors = mutableListOf<String>()
        pages.forEach { result -> result.onSuccess { (album, page, deleting) ->
            visited.add(album.tripId); cursors[album.tripId] = page.next
            pending += deleting + page.photos.filter { it.state == "DELETE_PENDING" }
            additions += page.photos.filter { it.state == "READY" }.map { it.copy(tripName = album.name) }
        }.onFailure { errors += it.message ?: "Không tải được một album." } }
        val removed = pending.map { it.tripId to it.url }.toSet()
        state.update { current -> current.copy(photos = sortMedia((current.photos + additions).filter { p -> p.tripId to p.url !in removed && current.albums.any { a -> a.tripId == p.tripId } }),
            pendingDeletes = pending.distinctBy(MediaPhoto::key), more = remaining.any { a -> a.tripId !in visited || cursors[a.tripId] != null },
            error = errors.firstOrNull()) }
    }

    fun upload(context: Context, tripId: String, uris: List<Uri>) {
        if (state.value.operation || uris.isEmpty()) return
        if (uris.distinct().size > 30) { state.update { it.copy(error = "Mỗi lần chọn tối đa 30 ảnh.") }; return }
        launchOperation {
            val drafts = uris.distinct().map { uri ->
                runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val id = UUID.randomUUID().toString()
                MediaUploadDraft(id, tripId, uri.toString(), "TravelMate_$id.jpg", System.currentTimeMillis()).also { repository.queue(it) }
            }
            uploadDrafts(context.applicationContext, drafts)
        }
    }
    fun retryUploads(context: Context) {
        if (state.value.operation) return
        launchOperation { uploadDrafts(context.applicationContext, repository.queuedUploads().filter { state.value.scopeTripId == null || it.tripId == state.value.scopeTripId }) }
    }
    private suspend fun uploadDrafts(context: Context, drafts: List<MediaUploadDraft>) {
        var success = 0
        val failures = mutableListOf<String>()
        drafts.forEachIndexed { index, draft ->
            state.update { it.copy(progress = "Đang tải ảnh ${index + 1}/${drafts.size}") }
            try {
                val uri = Uri.parse(draft.uri)
                val image = ImageCompressor.compressImageUri(context, uri, 1600, 85) ?: error("Không đọc được ảnh. Chọn lại hoặc bỏ ảnh khỏi hàng chờ.")
                val thumbnail = ImageCompressor.compressImageUri(context, uri, 320, 75) ?: error("Không tạo được ảnh xem trước.")
                val size = withContext(Dispatchers.IO) { BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeByteArray(image, 0, image.size, this) } }
                val photo = withTimeout(45_000) { repository.upload(draft, image, thumbnail, size.outWidth, size.outHeight) }
                state.update { it.copy(photos = sortMedia(it.photos + photo.copy(tripName = it.albums.find { a -> a.tripId == photo.tripId }?.name.orEmpty())),
                    albums = it.albums.map { a -> if (a.tripId == photo.tripId) a.copy(photoCount = a.photoCount + 1, coverUrl = photo.thumbnailUrl ?: photo.url) else a }) }
                success++
            } catch (e: TimeoutCancellationException) { failures += "Chưa tải xong ảnh. Ảnh còn trong hàng chờ để thử lại." }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { failures += e.message ?: "Không tải được ảnh." }
        }
        val pending = repository.queuedUploads()
        state.update { it.copy(uploads = pending, message = "Đã tải $success/${drafts.size} ảnh.", error = failures.firstOrNull()) }
    }
    fun discardUpload(draft: MediaUploadDraft) = launchOperation {
        repository.discardUpload(draft)
        val pending = repository.queuedUploads()
        state.update { it.copy(uploads = pending, message = "Đã bỏ thao tác ảnh và dọn file tạm đã tải nếu có.") }
    }
    fun delete(photos: List<MediaPhoto>) {
        if (state.value.operation) return
        launchOperation {
            var success = 0
            var kept = 0
            val failures = mutableListOf<String>()
            photos.distinctBy(MediaPhoto::key).forEachIndexed { index, photo ->
                state.update { it.copy(progress = "Đang xóa ảnh ${index + 1}/${photos.size}") }
                try {
                    val result = withTimeout(40_000) { repository.delete(photo) }
                    if (result.keptReferencedFile) kept++
                    success++
                    state.update { it.copy(photos = it.photos.filterNot { p -> p.key == photo.key },
                        pendingDeletes = it.pendingDeletes.filterNot { p -> p.key == photo.key },
                        albums = it.albums.map { a -> if (a.tripId == photo.tripId && result.removedFromAlbum) a.copy(photoCount = (a.photoCount - 1).coerceAtLeast(0)) else a }) }
                } catch (e: TimeoutCancellationException) { failures += "Chưa xác nhận xóa xong ảnh. Hãy tải lại và thử các mục còn chờ." }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { failures += e.message ?: "Không xóa được ảnh." }
            }
            state.update { it.copy(message = "Đã xóa $success/${photos.size} ảnh." + if (kept > 0) " Giữ $kept file đang được ảnh bìa/hoạt động sử dụng." else "",
                error = failures.firstOrNull()) }
        }
    }
    fun caption(photo: MediaPhoto, text: String) = launchOperation {
        repository.caption(photo, text)
        state.update { it.copy(photos = it.photos.map { p -> if (p.key == photo.key) p.copy(caption = text.trim()) else p }, message = "Đã lưu chú thích.") }
    }
    fun export(context: Context, photo: MediaPhoto, uri: Uri) = launchOperation {
        com.example.travelmate.util.MediaFileExporter.save(context.applicationContext, photo, uri)
        state.update { it.copy(message = "Đã lưu ảnh vào vị trí bạn chọn.") }
    }
    fun share(context: Context, photos: List<MediaPhoto>, onReady: (ArrayList<Uri>) -> Unit) = launchOperation {
        val uris = com.example.travelmate.util.MediaFileExporter.share(context.applicationContext, photos)
        onReady(uris)
    }
    private fun launchOperation(block: suspend () -> Unit) {
        if (state.value.operation) return
        state.update { it.copy(operation = true, progress = "Đang xử lý…", error = null, message = null) }
        viewModelScope.launch {
            try { withTimeout(180_000) { block() } }
            catch (e: TimeoutCancellationException) { state.update { it.copy(error = "Thao tác chưa hoàn tất. Các ảnh chưa tải xong vẫn được giữ trong hàng chờ.") } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.update { it.copy(error = e.message ?: "Không thực hiện được thao tác ảnh.") } }
            finally {
                val uploads = withContext(NonCancellable) { withTimeoutOrNull(3000) { runCatching { repository.queuedUploads() }.getOrNull() } }
                state.update { it.copy(operation = false, progress = "", uploads = uploads ?: it.uploads) }
            }
        }
    }
}
