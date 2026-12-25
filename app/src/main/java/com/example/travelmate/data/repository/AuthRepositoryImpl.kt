package com.example.travelmate.data.repository

import android.content.Context
import com.example.travelmate.data.local.PreferenceDataStore
import com.example.travelmate.data.local.AvatarUploadStore
import com.example.travelmate.domain.model.Category
import com.example.travelmate.domain.model.Destination
import com.example.travelmate.domain.model.User
import com.example.travelmate.domain.model.validatedSessionUser
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.util.NetworkResult
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val preferenceDataStore: PreferenceDataStore,
    private val avatarUploads: AvatarUploadStore,
    private val reviewRepository: ReviewRepository,
    private val tripRepository: TripRepository,
    private val json: Json,
    @ApplicationContext private val context: Context
) : AuthRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val usersRef = firestore.collection("users")
    private fun identity(uid: String) = usersRef.document(uid).collection("private").document("identity")
    private val destinationsRef = firestore.collection("destinations")

    override suspend fun login(email: String, password: String): NetworkResult<User> = withContext(Dispatchers.IO) {
        val trimmedEmail = email.trim()
        val trimmedPassword = password.trim()

        if (trimmedEmail.isEmpty() || trimmedPassword.isEmpty()) {
            return@withContext NetworkResult.Error("Vui long nhap day du email va mat khau")
        }

        try {
            val authResult = firebaseAuth.signInWithEmailAndPassword(trimmedEmail, trimmedPassword).await()
            val firebaseUser = authResult.user ?: return@withContext NetworkResult.Error("Xac thuc that bai")
            val uid = firebaseUser.uid
            val snapshot = usersRef.document(uid).get().await()

            if (snapshot.getBoolean("requiresEmailVerification") == true && !firebaseUser.isEmailVerified) {
                firebaseAuth.signOut()
                return@withContext NetworkResult.Error("Mở email xác thực trước khi đăng nhập. Bạn có thể gửi lại liên kết qua màn đăng ký.")
            }

            val user = if (snapshot.exists()) {
                readOwnIdentity(mapDocumentToUser(snapshot, uid))
            } else {
                User(uid = uid, email = firebaseUser.email ?: trimmedEmail, fullName = "Traveler").also {
                    usersRef.document(uid).set(it).await()
                }
            }

            if (user.isBlocked) {
                firebaseAuth.signOut()
                preferenceDataStore.clearUser()
                return@withContext NetworkResult.Error("Tai khoan cua ban da bi khoa.")
            }

            preferenceDataStore.saveUser(user)
            com.example.travelmate.worker.OfflineSyncScheduler.enqueue(context)
            NetworkResult.Success(user)
        } catch (e: Exception) {
            val errorMsg = when {
                e.message?.contains("user-not-found") == true -> "Tai khoan khong ton tai"
                e.message?.contains("wrong-password") == true -> "Mat khau khong chinh xac"
                else -> "Dang nhap that bai: ${e.message}"
            }
            NetworkResult.Error(errorMsg)
        }
    }

    override fun getUserProfile(uid: String): Flow<NetworkResult<User>> = flow {
        emit(NetworkResult.Loading)
        try {
            check(firebaseAuth.currentUser?.uid == uid) { "Bạn cần đăng nhập lại để tải hồ sơ." }
            if (withContext(Dispatchers.IO) { avatarUploads.pending(uid)?.conflict == false }) {
                com.example.travelmate.worker.OfflineSyncScheduler.enqueue(context)
            }
            val snapshot = usersRef.document(uid).get().await()
            if (firebaseAuth.currentUser?.uid != uid) {
                emit(NetworkResult.Error("Phiên đăng nhập đã thay đổi. Vui lòng thử lại."))
                return@flow
            }
            val user = readOwnIdentity(mapDocumentToUser(snapshot, uid))
            if (user.isBlocked) {
                firebaseAuth.signOut()
                preferenceDataStore.clearUser()
                emit(NetworkResult.Error("Tai khoan cua ban da bi khoa."))
                return@flow
            }
            preferenceDataStore.saveUser(user)
            emit(NetworkResult.Success(user))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            emit(NetworkResult.Error("Loi dong bo du lieu: ${e.message}"))
        }
    }

    private fun mapDocumentToUser(document: DocumentSnapshot, uid: String): User {
        return try {
            if (!document.exists()) {
                return User(uid = uid, email = firebaseAuth.currentUser?.email ?: "", fullName = "Thanh vien moi")
            }

            val data = document.data.orEmpty()
            val interests = (data["interests"] as? List<*>)?.mapNotNull { value ->
                try {
                    Category.valueOf(value.toString())
                } catch (e: Exception) {
                    null
                }
            }.orEmpty()

            fun safeInt(field: String): Int {
                return when (val value = data[field]) {
                    is Number -> value.toInt()
                    is String -> value.toIntOrNull() ?: 0
                    else -> 0
                }
            }

            fun safeDouble(field: String): Double {
                return when (val value = data[field]) {
                    is Number -> value.toDouble()
                    is String -> value.toDoubleOrNull() ?: 0.0
                    else -> 0.0
                }
            }

            User(
                uid = uid,
                email = data["email"] as? String ?: "",
                fullName = data["fullName"] as? String ?: "Traveler",
                photoUrl = data["photoUrl"] as? String ?: data["photoURL"] as? String,
                bio = data["bio"] as? String,
                location = data["location"] as? String,
                displayName = data["displayName"] as? String,
                isBlocked = data["isBlocked"] as? Boolean ?: false,
                blockedReason = data["blockedReason"] as? String,
                totalTrips = safeInt("totalTrips"),
                totalSpent = safeDouble("totalSpent"),
                upcomingTrips = safeInt("upcomingTrips"),
                interests = interests,
                wishlistIds = (data["wishlistIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                cccdNumber = data["cccdNumber"] as? String,
                cccdFullName = data["cccdFullName"] as? String,
                cccdDob = data["cccdDob"] as? String,
                cccdGender = data["cccdGender"] as? String,
                cccdAddress = data["cccdAddress"] as? String,
                cccdReadAt = data["cccdReadAt"] as? Long,
                isCccdChipRead = data["isCccdChipRead"] as? Boolean ?: false
            )
        } catch (e: Exception) {
            User(uid = uid, email = "", fullName = "User")
        }
    }

    override suspend fun signUp(email: String, password: String, name: String): NetworkResult<User> = withContext(Dispatchers.IO) {
        val address = email.trim()
        val fullName = name.trim()
        if (address.isBlank() || password.length < 6 || fullName.isBlank()) {
            return@withContext NetworkResult.Error("Kiểm tra họ tên, email và mật khẩu từ 6 ký tự.")
        }
        var signedInByRegistration = false
        try {
            val account = try {
                firebaseAuth.createUserWithEmailAndPassword(address, password).await().user
            } catch (_: com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                firebaseAuth.signInWithEmailAndPassword(address, password).await().user
            } ?: return@withContext NetworkResult.Error("Chưa tạo được tài khoản.")
            signedInByRegistration = true
            val ref = usersRef.document(account.uid)
            val existing = ref.get(com.google.firebase.firestore.Source.SERVER).await()
            if (account.isEmailVerified || (existing.exists() && existing.getBoolean("requiresEmailVerification") != true)) {
                return@withContext NetworkResult.Error("Email đã có tài khoản. Hãy đăng nhập hoặc đặt lại mật khẩu.")
            }
            if (!existing.exists()) ref.set(mapOf(
                "uid" to account.uid, "email" to address, "fullName" to fullName,
                "requiresEmailVerification" to true
            )).await()
            account.sendEmailVerification().await()
            NetworkResult.Success(User(uid = account.uid, email = address, fullName = existing.getString("fullName") ?: fullName))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            NetworkResult.Error("Chưa gửi được email xác thực. Hãy kiểm tra thông tin và thử lại.", error)
        } finally {
            if (signedInByRegistration) firebaseAuth.signOut()
        }
    }

    override suspend fun forgotPassword(email: String): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        try {
            firebaseAuth.sendPasswordResetEmail(email.trim()).await()
            NetworkResult.Success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: com.google.firebase.auth.FirebaseAuthInvalidUserException) {
            NetworkResult.Success(Unit)
        } catch (error: Exception) {
            NetworkResult.Error("Chưa gửi được liên kết đặt lại mật khẩu. Hãy thử lại.", error)
        }
    }

    override suspend fun getCurrentUser(): User? {
        return try {
            if (firebaseAuth.currentUser == null) return null
            validatedSessionUser(
                withTimeoutOrNull(2000) { preferenceDataStore.currentUser.first() },
                firebaseAuth.currentUser?.uid
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            null
        }
    }

    override fun observeUser(): Flow<User?> = preferenceDataStore.currentUser.map { cachedUser ->
        validatedSessionUser(cachedUser, firebaseAuth.currentUser?.uid)
    }

    private suspend fun readOwnIdentity(user: User): User {
        val snapshot = try {
            identity(user.uid).get().await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return if (snapshot?.exists() == true) readIdentity(user, snapshot) else user
    }

    private fun readIdentity(user: User, snapshot: DocumentSnapshot) = user.copy(
        cccdNumber = snapshot.getString("cccdNumber"),
        cccdFullName = snapshot.getString("cccdFullName"),
        cccdDob = snapshot.getString("cccdDob"),
        cccdGender = snapshot.getString("cccdGender"),
        cccdAddress = snapshot.getString("cccdAddress"),
        cccdReadAt = snapshot.getLong("cccdReadAt"),
        isCccdChipRead = false
    )

    override fun listenToUserRealtime(uid: String): Flow<User?> =
        profileSnapshots(usersRef.document(uid)).combine(profileSnapshots(identity(uid), optional = true)) { profile, privateInfo ->
            if (firebaseAuth.currentUser?.uid != uid || profile == null) return@combine null
            val user = mapDocumentToUser(profile, uid)
            val result = if (privateInfo?.exists() == true) readIdentity(user, privateInfo) else user
            preferenceDataStore.saveUser(result)
            result
        }

    private fun profileSnapshots(ref: com.google.firebase.firestore.DocumentReference, optional: Boolean = false): Flow<DocumentSnapshot?> = callbackFlow {
        val registration = ref.addSnapshotListener { snapshot, error ->
            when {
                error == null -> trySend(snapshot)
                optional -> trySend(null)
                else -> close(error)
            }
        }
        awaitClose { registration.remove() }
    }

    override fun logout() {
        firebaseAuth.signOut()
        repositoryScope.launch { preferenceDataStore.clearUser() }
    }

    override fun updateProfile(
        name: String,
        displayName: String?,
        location: String?,
        bio: String?,
        interests: List<Category>,
        photoUrl: String?
    ): Flow<NetworkResult<User>> = flow {
        val uid = firebaseAuth.currentUser?.uid ?: return@flow
        emit(NetworkResult.Loading)
        try {
            val updates = mutableMapOf<String, Any?>(
                "fullName" to name.trim(),
                "displayName" to (displayName ?: ""),
                "location" to (location ?: ""),
                "bio" to (bio ?: ""),
                "interests" to interests.map { it.name }
            )
            photoUrl?.let { updates["photoUrl"] = it }

            usersRef.document(uid).set(updates, SetOptions.merge()).await()
            val user = readOwnIdentity(mapDocumentToUser(usersRef.document(uid).get().await(), uid))
            preferenceDataStore.saveUser(user)
            repositoryScope.launch {
                try {
                    reviewRepository.refreshReviewAuthor(uid)
                    tripRepository.refreshTripMemberProfile(uid)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    android.util.Log.w("AuthRepository", "Profile copies could not be refreshed")
                }
            }
            emit(NetworkResult.Success(user))
        } catch (e: Exception) {
            emit(NetworkResult.Error(e.message ?: "Loi"))
        }
    }

    override fun checkDatabaseStatus(): Flow<NetworkResult<Boolean>> = flow {
        try {
            usersRef.limit(1).get().await()
            emit(NetworkResult.Success(true))
        } catch (e: Exception) {
            emit(NetworkResult.Error("Loi ket noi DB"))
        }
    }

    override fun seedTestData(): Flow<NetworkResult<Unit>> = flow {
        emit(NetworkResult.Loading)
        try {
            val jsonString = context.assets.open("data/seed_data.json").bufferedReader().use { it.readText() }
            val root = json.parseToJsonElement(jsonString).jsonObject
            val destinations = root["destinations"]?.jsonObject.orEmpty()
            val batch = firestore.batch()
            destinations.forEach { (key, value) ->
                val destination = json.decodeFromJsonElement<Destination>(value)
                batch.set(destinationsRef.document(key), destination.copy(id = destination.id.ifEmpty { key }))
            }
            batch.commit().await()
            emit(NetworkResult.Success(Unit))
        } catch (e: Exception) {
            emit(NetworkResult.Error(e.message ?: "Loi"))
        }
    }

    private fun JsonElement.toAny(): Any? {
        return when (this) {
            is JsonPrimitive -> {
                if (isString) content else booleanOrNull ?: longOrNull ?: doubleOrNull ?: content
            }
            is JsonObject -> mapValues { it.value.toAny() }
            is JsonArray -> map { it.toAny() }
        }
    }

    override fun isFirstTime(): Flow<Boolean> = preferenceDataStore.isFirstTime

    override suspend fun setFirstTime(isFirst: Boolean) = preferenceDataStore.setFirstTime(isFirst)

    override fun toggleWishlist(destinationId: String, destination: Destination?): Flow<NetworkResult<Boolean>> = flow {
        val uid = firebaseAuth.currentUser?.uid ?: return@flow
        emit(NetworkResult.Loading)
        try {
            val userRef = usersRef.document(uid)
            val savedRef = userRef.collection("savedPlaces").document(destinationId)
            val added = firestore.runTransaction { transaction ->
                val snapshot = transaction.get(userRef)
                val current = (snapshot.get("wishlistIds") as? List<*>)?.mapNotNull { it as? String }?.toMutableList()
                    ?: mutableListOf()
                val isAdded = if (current.contains(destinationId)) {
                    current.remove(destinationId)
                    transaction.delete(savedRef)
                    false
                } else {
                    current.add(destinationId)
                    if (destination?.id == destinationId) {
                        transaction.set(savedRef, mapOf(
                            "id" to destination.id, "name" to destination.name, "location" to destination.location,
                            "country" to destination.country, "province" to destination.province,
                            "latitude" to destination.latitude, "longitude" to destination.longitude,
                            "categoryTags" to destination.categoryTags,
                            "coverImage" to destination.coverImage?.takeUnless {
                                it.contains("apiKey=", ignoreCase = true) || it.contains("api_key=", ignoreCase = true)
                            }
                        ))
                    }
                    true
                }
                transaction.set(userRef, mapOf("wishlistIds" to current), SetOptions.merge())
                isAdded
            }.await()
            preferenceDataStore.saveUser(readOwnIdentity(mapDocumentToUser(userRef.get().await(), uid)))
            emit(NetworkResult.Success(added))
        } catch (e: Exception) {
            emit(NetworkResult.Error(e.message ?: "Loi"))
        }
    }

    override suspend fun queueAvatar(uid: String, previousUrl: String?, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        check(firebaseAuth.currentUser?.uid == uid) { "Phiên đăng nhập đã thay đổi." }
        avatarUploads.stage(uid, previousUrl, jpeg)
        com.example.travelmate.worker.OfflineSyncScheduler.enqueue(context)
    }

    override suspend fun changePassword(oldPassword: String, newPassword: String): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = firebaseAuth.currentUser ?: return@withContext NetworkResult.Error("Chua dang nhap")
            val credential = EmailAuthProvider.getCredential(user.email!!, oldPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            NetworkResult.Success(Unit)
        } catch (e: Exception) {
            NetworkResult.Error(e.message ?: "Loi")
        }
    }

    override fun saveCccdRead(
        cccdNumber: String,
        fullName: String,
        dob: String,
        gender: String,
        address: String
    ): Flow<NetworkResult<User>> = flow {
        emit(NetworkResult.Loading)
        try {
            val user = getCurrentUser() ?: error("Bạn cần đăng nhập lại.")
            val fields = mapOf(
                "cccdNumber" to cccdNumber, "cccdFullName" to fullName, "cccdDob" to dob,
                "cccdGender" to gender, "cccdAddress" to address, "cccdReadAt" to System.currentTimeMillis()
            )
            require(cccdNumber.matches(Regex("[0-9]{12}")) && fullName.isNotBlank()) { "Dữ liệu QR không hợp lệ." }
            val updated = withTimeoutOrNull(15_000) {
                firestore.batch().apply {
                    set(identity(user.uid), fields)
                    val legacyFields = (fields.keys + listOf("isCccdChipRead", "cccdPhotoBase64", "isCccdVerified"))
                        .associateWith { FieldValue.delete() }
                    update(usersRef.document(user.uid), legacyFields)
                }.commit().await()
                readIdentity(user, identity(user.uid).get().await())
            } ?: error("Chưa xác nhận lưu QR trên máy chủ. Kiểm tra kết nối rồi mở lại hồ sơ.")
            check(firebaseAuth.currentUser?.uid == user.uid) { "Phiên đăng nhập đã thay đổi." }
            preferenceDataStore.saveUser(updated)
            emit(NetworkResult.Success(updated))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emit(NetworkResult.Error(error.message ?: "Chưa lưu được dữ liệu QR.", error))
        }
    }
}
