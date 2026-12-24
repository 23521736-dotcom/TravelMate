package com.example.travelmate.media

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.travelmate.MainActivity
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.MediaRepository
import com.example.travelmate.ui.screen.PhotoLibraryScreen
import com.example.travelmate.ui.theme.TravelMateTheme
import com.example.travelmate.ui.viewmodel.PhotoLibraryViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PhotoLibraryRegressionTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private class Library : MediaRepository {
        val removed = mutableListOf<String>()
        var failingId: String? = null
        val access = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String?>>(mapOf("a" to "OWNER", "b" to "VIEWER"))
        override fun observeAccess(tripIds: List<String>) = access
        private val photos = mutableListOf(legacyPhoto("a", "QA Hanoi", "https://example.invalid/old.jpg"),
            MediaPhoto("new", "a", "QA Hanoi", "https://example.invalid/new.jpg", createdAt = 1_797_000_000_000),
            MediaPhoto("readonly", "b", "QA Hue", "https://example.invalid/view.jpg"))
        override suspend fun albums() = listOf(MediaAlbum("a", "QA Hanoi", null, 2, true), MediaAlbum("b", "QA Hue", null, 1, false))
        override suspend fun page(tripId: String, cursor: String?, knownUrls: Set<String>, limit: Int) = MediaPage(photos.filter { it.tripId == tripId }, null)
        override suspend fun pendingDeletes(tripId: String) = emptyList<MediaPhoto>()
        override suspend fun queuedUploads() = emptyList<MediaUploadDraft>()
        override suspend fun queue(draft: MediaUploadDraft) = Unit
        override suspend fun discardUpload(draft: MediaUploadDraft) = Unit
        override suspend fun upload(draft: MediaUploadDraft, image: ByteArray, thumbnail: ByteArray, width: Int, height: Int): MediaPhoto = error("No upload in fixture")
        override suspend fun delete(photo: MediaPhoto): MediaDeleteResult {
            if (photo.id == failingId) error("Lỗi một ảnh, có thể thử lại")
            removed += photo.key; photos.removeAll { it.key == photo.key }; return MediaDeleteResult(photo, false)
        }
        override suspend fun caption(photo: MediaPhoto, text: String) = Unit
    }
    private fun show(repository: Library = Library(), trip: String? = null): Library {
        rule.runOnUiThread { rule.activity.setContent { TravelMateTheme { PhotoLibraryScreen(tripId = trip, viewModel = PhotoLibraryViewModel(repository)) } } }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("3 ảnh đã tải").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("2 ảnh đã tải").fetchSemanticsNodes().isNotEmpty() }
        return repository
    }
    @Test fun globalLibraryLabelsSourcesAndKeepsUnknownDateHonest() {
        show()
        rule.onNodeWithText("Thư viện ảnh").assertExists()
        rule.onNodeWithText("Album theo chuyến").assertExists()
        rule.onNodeWithText("Ảnh cũ • chưa có ngày tải").assertExists()
    }
    @Test fun viewerKeepsDownloadShareAndDeleteActionsInsideVisibleWindow() {
        show(trip = "a")
        rule.onAllNodesWithContentDescription("Ảnh chuyến QA Hanoi")[0].performClick()
        rule.onNodeWithContentDescription("Tải ảnh về").assertIsDisplayed()
        rule.onNodeWithContentDescription("Chia sẻ ảnh").assertIsDisplayed()
        rule.onNodeWithContentDescription("Xóa ảnh này").assertIsDisplayed()
    }
    @Test fun deletingLastViewedPhotoKeepsViewerOnRemainingPhoto() {
        show(trip = "a")
        rule.onAllNodesWithContentDescription("Ảnh chuyến QA Hanoi")[1].performClick()
        rule.onNodeWithText("2/2").assertExists()
        rule.onNodeWithContentDescription("Xóa ảnh này").performClick()
        rule.onNodeWithText("Xóa ảnh").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("1/1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Đóng ảnh").assertIsDisplayed()
    }
    @Test fun cancelBulkDeleteNeverCallsRepositoryAndOnlyEditablePhotosAreSelected() {
        val repository = show()
        rule.onNodeWithText("Chọn ảnh").performClick()
        rule.onNodeWithText("Chọn tất cả đã tải").performClick()
        rule.onNodeWithText("Đã chọn 2 ảnh").assertExists()
        rule.onNodeWithContentDescription("Xóa ảnh đã chọn").performClick()
        rule.onNodeWithText("Xóa 2 ảnh?").assertExists()
        rule.onNodeWithText("Hủy").performClick()
        rule.runOnIdle { assertTrue(repository.removed.isEmpty()) }
    }
    @Test fun bulkDeleteUpdatesLibraryAndRecordsOnlySelectedOwnedAlbum() {
        val repository = show()
        rule.onNodeWithText("Chọn ảnh").performClick()
        rule.onNodeWithText("Chọn tất cả đã tải").performClick()
        rule.onNodeWithContentDescription("Xóa ảnh đã chọn").performClick()
        rule.onNodeWithText("Xóa ảnh").performClick()
        rule.waitUntil(5_000) { repository.removed.size == 2 }
        rule.runOnIdle { assertTrue(repository.removed.all { it.startsWith("a/") }) }
    }
    @Test fun openingScopedAlbumDoesNotMixPhotosFromOtherTrips() {
        show(trip = "a")
        rule.onNodeWithText("2 ảnh đã tải").assertExists()
        rule.onAllNodesWithContentDescription("Ảnh chuyến QA Hue").assertCountEquals(0)
    }
    @Test fun losingMembershipRemovesPhotosWithoutReopeningTheLibrary() {
        val repository = show()
        repository.access.value = mapOf("a" to null, "b" to "VIEWER")
        rule.waitUntil(5_000) { rule.onAllNodesWithText("1 ảnh đã tải").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithContentDescription("Ảnh chuyến QA Hanoi").assertCountEquals(0)
    }
    @Test fun partialDeleteKeepsFailedPhotoAndReportsAccurateResult() {
        val repository = show(Library().apply { failingId = "new" })
        rule.onNodeWithText("Chọn ảnh").performClick()
        rule.onNodeWithText("Chọn tất cả đã tải").performClick()
        rule.onNodeWithContentDescription("Xóa ảnh đã chọn").performClick()
        rule.onNodeWithText("Xóa ảnh").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Đã xóa 1/2 ảnh.").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnIdle { assertEquals(1, repository.removed.size) }
        rule.onNodeWithText("Lỗi một ảnh, có thể thử lại").assertExists()
    }
    @Test fun fiveHundredPhotosAcrossTwentyTripsLoadInBoundedPages() {
        val calls = mutableListOf<String>()
        val repository = object : MediaRepository by Library() {
            override suspend fun albums() = (1..20).map { MediaAlbum("trip$it", "QA $it", null, 25, true) }
            override fun observeAccess(tripIds: List<String>) = kotlinx.coroutines.flow.emptyFlow<Map<String, String?>>()
            override suspend fun page(tripId: String, cursor: String?, knownUrls: Set<String>, limit: Int): MediaPage {
                calls += tripId
                return MediaPage((1..25).map { MediaPhoto("photo$it", tripId, tripId, "https://example.invalid/$tripId/$it.jpg") }, null)
            }
        }
        lateinit var model: PhotoLibraryViewModel
        rule.runOnUiThread { model = PhotoLibraryViewModel(repository); model.open(null) }
        rule.waitUntil(5_000) { !model.uiState.value.loading }
        rule.runOnIdle { assertEquals(3, calls.size); assertEquals(75, model.uiState.value.photos.size); assertTrue(model.uiState.value.more); model.loadMore() }
        rule.waitUntil(5_000) { !model.uiState.value.loadingMore }
        rule.runOnIdle { assertEquals(6, calls.size); assertEquals(150, model.uiState.value.photos.size); assertEquals(6, calls.distinct().size) }
    }
}
