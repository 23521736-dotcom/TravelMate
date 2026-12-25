package com.example.travelmate.data.remote

import com.example.travelmate.data.local.AvatarUploadStore
import com.example.travelmate.data.local.PreferenceDataStore
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.domain.repository.TripRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class FirestoreAvatarWrites @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val uploads: AvatarUploadStore,
    private val storage: SupabaseService,
    private val preferences: PreferenceDataStore,
    private val reviews: ReviewRepository,
    private val trips: TripRepository
) {
    suspend fun sync(uid: String) {
        val draft = uploads.pending(uid)?.takeUnless { it.conflict } ?: return
        check(auth.currentUser?.uid == uid)
        val profile = firestore.collection("users").document(uid)
        val path = "profiles/$uid/${draft.id}.jpg"
        val url = storage.publicUrl(path)
        val current = profile.get(Source.SERVER).await()
        check(current.exists()) { "Chưa tìm thấy hồ sơ để cập nhật ảnh đại diện." }
        val currentUrl = current.getString("photoUrl")
        if (currentUrl != url) {
            if (currentUrl.orEmpty() != draft.previousUrl.orEmpty()) {
                uploads.markConflict(uid, draft)
                return
            }
            val image = uploads.image(uid, draft.id) ?: return
            check(auth.currentUser?.uid == uid)
            storage.uploadImage(path, image)
            val published = firestore.runTransaction { tx ->
                check(auth.currentUser?.uid == uid)
                val snapshot = tx.get(profile)
                val previous = snapshot.getString("photoUrl")
                if (previous == url) return@runTransaction true
                if (!snapshot.exists() || previous.orEmpty() != draft.previousUrl.orEmpty()) return@runTransaction false
                tx.update(profile, "photoUrl", url)
                true
            }.await()
            if (!published) {
                storage.deleteImages(listOf(path))
                uploads.markConflict(uid, draft)
                return
            }
        }
        val confirmed = profile.get(Source.SERVER).await()
        check(auth.currentUser?.uid == uid)
        val confirmedUrl = confirmed.getString("photoUrl")
        if (confirmedUrl != url) {
            uploads.markConflict(uid, draft)
            return
        }
        preferences.cacheAvatar(uid, url)
        reviews.refreshReviewAuthor(uid)
        trips.refreshTripMemberProfile(uid)
        uploads.remove(uid, draft.id)
    }
}
