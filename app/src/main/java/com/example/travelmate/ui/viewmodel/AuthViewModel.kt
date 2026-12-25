package com.example.travelmate.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Category
import com.example.travelmate.domain.model.User
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.usecase.auth.ForgotPasswordUseCase
import com.example.travelmate.domain.usecase.auth.LoginUseCase
import com.example.travelmate.domain.usecase.auth.SignUpUseCase
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.ui.state.AuthUiState
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val signUpUseCase: SignUpUseCase,
    private val forgotPasswordUseCase: ForgotPasswordUseCase,
    private val repository: AuthRepository,
    private val destinationRepository: DestinationRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()


    init {
        checkSession()
        observeFirstTime()
        viewModelScope.launch {
            repository.observeUser().filterNotNull().collect { user ->
                _uiState.update { current -> if (current.user?.uid == user.uid) current.copy(user = user) else current }
            }
        }
    }

    private fun observeFirstTime() {
        viewModelScope.launch {
            repository.isFirstTime().collect { isFirst ->
                _uiState.update { it.copy(isFirstTime = isFirst) }
            }
        }
    }

    private fun checkSession() {
        viewModelScope.launch {
            try {
                android.util.Log.d("AuthViewModel", "Checking session...")
                repository.getCurrentUser()?.let { user ->
                    _uiState.update { it.copy(user = user, isCheckingSession = false) }
                    refreshUserProfile(user.uid)
                } ?: run {
                    android.util.Log.d("AuthViewModel", "No active session found")
                    _uiState.update { it.copy(isCheckingSession = false) }
                }
            } catch (e: Exception) {
                android.util.Log.e("AuthViewModel", "Error checking session", e)
                _uiState.update { it.copy(isCheckingSession = false) }
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setFirstTime(false)
        }
    }

    private fun refreshUserProfile(uid: String) {
        viewModelScope.launch {
            repository.getUserProfile(uid).collect { result ->
                if (result is NetworkResult.Success) {
                    _uiState.update { it.copy(user = result.data) }
                }
            }
        }
    }

    fun login(email: String, password: String) {
        val trimmedEmail = email.trim()
        val trimmedPassword = password.trim()
        
        when {
            trimmedEmail.isEmpty() -> {
                _uiState.update { it.copy(error = "Email không được để trống") }
                return
            }
            !isValidEmail(trimmedEmail) -> {
                _uiState.update { it.copy(error = "Định dạng email không hợp lệ") }
                return
            }
            trimmedPassword.isEmpty() -> {
                _uiState.update { it.copy(error = "Mật khẩu không được để trống") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = loginUseCase(trimmedEmail, trimmedPassword)
            when (result) {
                is NetworkResult.Success -> _uiState.update { it.copy(isLoading = false, isSuccess = true, user = result.data) }
                is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                else -> _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun signUp(email: String, password: String, name: String) {
        val trimmedEmail = email.trim()
        val trimmedPassword = password.trim()
        val trimmedName = name.trim()
        
        if (trimmedEmail.isEmpty() || trimmedPassword.isEmpty() || trimmedName.isEmpty()) {
            _uiState.update { it.copy(error = "Vui lòng điền đầy đủ thông tin") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = signUpUseCase(trimmedEmail, trimmedPassword, trimmedName)
            when (result) {
                is NetworkResult.Success -> {
                    _uiState.update { it.copy(
                        isLoading = false, 
                        isSuccess = false, 
                        isAwaitingEmailVerification = true,
                        user = result.data
                    ) }
                }
                is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                else -> _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun forgotPassword(email: String) {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) {
            _uiState.update { it.copy(error = "Vui lòng nhập email") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = forgotPasswordUseCase(trimmedEmail)
            when (result) {
                is NetworkResult.Success -> _uiState.update { it.copy(isLoading = false, isResetEmailRequested = true) }
                is NetworkResult.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                else -> _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun updateFullProfile(
        name: String,
        displayName: String?,
        location: String?,
        bio: String?,
        interests: List<Category>,
        photoUri: Uri? = null
    ) {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, isSuccess = false, avatarQueued = false) }
            try {
                val user = repository.getCurrentUser() ?: error("Bạn cần đăng nhập lại.")
                val formUser = _uiState.value.user?.takeIf { it.uid == user.uid } ?: user
                val jpeg = photoUri?.let {
                    com.example.travelmate.util.ImageCompressor.compressImageUri(context, it, maxDimension = 768)
                        ?: error("Không đọc được ảnh đại diện. Hãy chọn lại ảnh.")
                }
                val textChanged = name.trim() != formUser.fullName.orEmpty() ||
                    displayName.orEmpty() != formUser.displayName.orEmpty() ||
                    location.orEmpty() != formUser.location.orEmpty() ||
                    bio.orEmpty() != formUser.bio.orEmpty() || interests != formUser.interests
                check(repository.getCurrentUser()?.uid == user.uid) { "Phiên đăng nhập đã thay đổi." }
                val saved = if (textChanged) {
                    when (val result = repository.updateProfile(name, displayName, location, bio, interests)
                        .first { it !is NetworkResult.Loading }) {
                        is NetworkResult.Success -> result.data
                        is NetworkResult.Error -> error(result.message)
                        NetworkResult.Loading -> error("Chưa lưu được thông tin hồ sơ.")
                    }
                } else user
                if (jpeg != null) repository.queueAvatar(user.uid, formUser.photoUrl, jpeg)
                _uiState.update { it.copy(user = saved, isSuccess = true, avatarQueued = jpeg != null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.message ?: "Chưa lưu được hồ sơ.") }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun logout() {
        repository.logout()
        _uiState.update { AuthUiState(isCheckingSession = false) }
    }

    fun changePassword(oldPass: String, newPass: String) {
        if (oldPass.isEmpty() || newPass.isEmpty()) {
            _uiState.update { it.copy(error = "Vui lòng nhập đầy đủ thông tin") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = repository.changePassword(oldPass, newPass)
            when (result) {
                is NetworkResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, isSuccess = true, error = "Đổi mật khẩu thành công!") }
                }
                is NetworkResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
                else -> {}
            }
        }
    }

    fun toggleWishlist(destination: com.example.travelmate.domain.model.Destination) {
        viewModelScope.launch {
            repository.toggleWishlist(destination.id, destination).collect { result ->
                if (result is NetworkResult.Success) {
                    val currentUser = repository.getCurrentUser()
                    _uiState.update { it.copy(user = currentUser) }
                }
            }
        }
    }

    fun clearSuccessState() {
        _uiState.update { it.copy(isSuccess = false, isLoading = false, error = null) }
    }

    fun setError(message: String) {
        _uiState.update { it.copy(error = message) }
    }

    fun seedDestinationsAndReviews(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            destinationRepository.seedDatabase().collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(isLoading = false) }
                        onSuccess()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = result.message) }
                    }
                }
            }
        }
    }

    fun seedDatabase(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            destinationRepository.seedDatabase().collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> {
                        repository.seedTestData().collect { testResult ->
                            when (testResult) {
                                is NetworkResult.Success -> {
                                    _uiState.update { it.copy(isLoading = false, error = "Đã nạp toàn bộ dữ liệu thành công!") }
                                    onSuccess()
                                }
                                is NetworkResult.Error -> {
                                    _uiState.update { it.copy(isLoading = false, error = "Lỗi nạp dữ liệu mẫu: ${testResult.message}") }
                                }
                                else -> {}
                            }
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = result.message) }
                    }
                }
            }
        }
    }

    fun resetState() {
        viewModelScope.launch {
            android.util.Log.d("AuthViewModel", "Resetting state...")
            val currentUser = repository.getCurrentUser()
            _uiState.update { 
                AuthUiState(
                    user = currentUser, 
                    isSuccess = false, 
                    error = null, 
                    isLoading = false,
                    isCheckingSession = false
                ) 
            }
        }
    }

    fun saveCccdRead(
        cccdNumber: String,
        fullName: String,
        dob: String,
        gender: String,
        address: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            repository.saveCccdRead(cccdNumber, fullName, dob, gender, address).collect { result ->
                when (result) {
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(user = result.data) }
                        onResult(true)
                    }
                    is NetworkResult.Error -> onResult(false)
                    NetworkResult.Loading -> Unit
                }
            }
        }
    }

    private fun isValidEmail(email: String): Boolean {
        return android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }
}
