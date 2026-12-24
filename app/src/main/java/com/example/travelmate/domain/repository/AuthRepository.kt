package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.Category
import com.example.travelmate.domain.model.User
import com.example.travelmate.util.NetworkResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun login(email: String, password: String): NetworkResult<User>
    fun getUserProfile(uid: String): Flow<NetworkResult<User>>
    suspend fun signUp(email: String, password: String, name: String): NetworkResult<User>
    suspend fun forgotPassword(email: String): NetworkResult<Unit>
    suspend fun getCurrentUser(): User?
    fun logout()
    fun updateProfile(
        name: String,
        displayName: String?,
        location: String?,
        bio: String?,
        interests: List<Category>,
        photoUrl: String? = null
    ): Flow<NetworkResult<User>>
    fun checkDatabaseStatus(): Flow<NetworkResult<Boolean>>
    fun seedTestData(): Flow<NetworkResult<Unit>>
    fun isFirstTime(): Flow<Boolean>
    suspend fun setFirstTime(isFirst: Boolean)
    fun toggleWishlist(destinationId: String, destination: com.example.travelmate.domain.model.Destination? = null): Flow<NetworkResult<Boolean>>
    fun uploadImage(path: String, byteArray: ByteArray): Flow<NetworkResult<String>>
    suspend fun changePassword(oldPassword: String, newPassword: String): NetworkResult<Unit>
    fun observeUser(): Flow<User?>
    fun listenToUserRealtime(uid: String): Flow<User?>
    fun saveCccdRead(
        cccdNumber: String,
        fullName: String,
        dob: String,
        gender: String,
        address: String
    ): Flow<NetworkResult<User>>
}
