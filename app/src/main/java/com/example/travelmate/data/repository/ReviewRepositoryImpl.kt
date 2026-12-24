package com.example.travelmate.data.repository

import com.example.travelmate.domain.model.Review
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.util.NetworkResult
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject

class ReviewRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val storage: com.example.travelmate.data.remote.SupabaseService
) : ReviewRepository {

    private val reviewsRef = firestore.collection("reviews")
    private val userReviewsRef = firestore.collection("user_reviews")

    private fun destinationReviews(destinationId: String) =
        reviewsRef.document(destinationId).collection("items")

    private fun userReviews(userId: String) =
        userReviewsRef.document(userId).collection("items")

    override fun getReviewsForDestination(destinationId: String): Flow<NetworkResult<List<Review>>> = callbackFlow {
        android.util.Log.d("ReviewRepo", "Fetching reviews for destination: $destinationId")
        trySend(NetworkResult.Loading)

        val registration = destinationReviews(destinationId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("ReviewRepo", "Firestore error: ${error.message}")
                    trySend(NetworkResult.Error("Loi ket noi Firebase"))
                    return@addSnapshotListener
                }

                try {
                    val reviews = snapshot?.documents
                        ?.mapNotNull { doc -> doc.toObject(Review::class.java)?.copy(id = doc.id, destinationId = destinationId) }
                        ?: emptyList()
                    android.util.Log.d("ReviewRepo", "Successfully fetched ${reviews.size} reviews for $destinationId")
                    trySend(NetworkResult.Success(reviews))
                } catch (e: Exception) {
                    android.util.Log.e("ReviewRepo", "Error processing reviews: ${e.message}")
                    trySend(NetworkResult.Error("Loi xu ly du lieu danh gia"))
                }
            }

        awaitClose { registration.remove() }
    }

    override fun getUserReviews(userId: String): Flow<NetworkResult<List<Review>>> = callbackFlow {
        android.util.Log.d("ReviewRepo", "Fetching reviews for user: $userId")
        trySend(NetworkResult.Loading)

        val registration = userReviews(userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(NetworkResult.Error("Loi ket noi Firebase"))
                    return@addSnapshotListener
                }

                try {
                    val reviews = snapshot?.documents
                        ?.mapNotNull { doc -> doc.toObject(Review::class.java)?.copy(id = doc.id, userId = userId) }
                        ?: emptyList()
                    trySend(NetworkResult.Success(reviews))
                } catch (e: Exception) {
                    trySend(NetworkResult.Error("Loi xu ly du lieu danh gia cua toi"))
                }
            }

        awaitClose { registration.remove() }
    }

    private fun deletion(uid: String, id: String) = firestore.collection("users").document(uid)
        .collection("reviewDeletes").document(id)

    override suspend fun isReviewDeleted(userId: String, id: String): Boolean =
        deletion(userId, id).get(com.google.firebase.firestore.Source.SERVER).await().exists()

    override fun addReview(review: Review): Flow<NetworkResult<Unit>> = request {
        check(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid == review.userId)
        val id = review.id.ifEmpty { UUID.randomUUID().toString() }
        val finalReview = review.copy(id = id)
        val ref = destinationReviews(review.destinationId).document(id)
        firestore.runTransaction { tx ->
            if (tx.get(deletion(review.userId, id)).exists()) {
                throw com.example.travelmate.data.model.TripEditConflict("Đánh giá này đã được xóa.")
            }
            val current = tx.get(ref)
            check(!current.exists() || current.getString("userId") == review.userId)
            tx.set(ref, finalReview)
            tx.set(userReviews(review.userId).document(id), finalReview)
            Unit
        }.await()
    }

    override fun deleteReview(destinationId: String, reviewId: String): Flow<NetworkResult<Unit>> = request {
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: error("Bạn cần đăng nhập lại.")
        val ref = destinationReviews(destinationId).document(reviewId)
        val own = userReviews(uid).document(reviewId)
        val ledger = deletion(uid, reviewId)
        val paths = firestore.runTransaction { tx ->
            val current = tx.get(ref)
            val existing = tx.get(ledger)
            if (existing.getBoolean("completed") == true) return@runTransaction null
            if (current.exists()) require(current.getString("userId") == uid) { "Bạn chỉ được xóa đánh giá của mình." }
            val urls = (current.get("imageUrls") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val files = urls.mapNotNull(storage::pathOf).filter { it.startsWith("reviews/$destinationId/$reviewId/") }
            if (!existing.exists()) tx.set(ledger, mapOf("destinationId" to destinationId, "paths" to files, "completed" to false))
            (existing.get("paths") as? List<*>)?.filterIsInstance<String>() ?: files
        }.await() ?: return@request
        storage.deleteImages(paths)
        firestore.runTransaction { tx ->
            val current = tx.get(ref)
            val currentIndex = tx.get(own)
            if (current.exists()) tx.delete(ref)
            if (currentIndex.exists()) tx.delete(own)
            tx.update(ledger, mapOf("completed" to true, "paths" to emptyList<String>()))
            Unit
        }.await()
    }

    private fun request(block: suspend () -> Unit): Flow<NetworkResult<Unit>> = kotlinx.coroutines.flow.flow {
        emit(NetworkResult.Loading)
        try {
            block()
            emit(NetworkResult.Success(Unit))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emit(NetworkResult.Error(error.message ?: "Chưa lưu được đánh giá.", error))
        }
    }

    override suspend fun updateUserInReviews(userId: String, newName: String, newPhotoUrl: String?) {
        try {
            val snapshot = userReviews(userId).get().await()
            if (!snapshot.isEmpty) {
                val batch = firestore.batch()
                snapshot.documents.forEach { doc ->
                    val destinationId = doc.getString("destinationId")
                    val updates = mapOf("userName" to newName, "userPhotoUrl" to newPhotoUrl)
                    batch.update(doc.reference, updates)
                    if (!destinationId.isNullOrEmpty()) {
                        batch.update(destinationReviews(destinationId).document(doc.id), updates)
                    }
                }
                batch.commit().await()
                android.util.Log.d("ReviewRepo", "Successfully updated user info in ${snapshot.size()} review locations")
            }
        } catch (e: Exception) {
            android.util.Log.e("ReviewRepo", "Error updating user info in reviews: ${e.message}")
        }
    }
}
