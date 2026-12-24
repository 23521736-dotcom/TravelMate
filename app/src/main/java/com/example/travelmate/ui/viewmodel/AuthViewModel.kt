package com.example.travelmate.ui.viewmodel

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val signUpUseCase: SignUpUseCase,
    private val forgotPasswordUseCase: ForgotPasswordUseCase,
    private val repository: AuthRepository,
    private val destinationRepository: DestinationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()


    init {
        checkSession()
        observeFirstTime()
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
                    android.util.Log.d("AuthViewModel", "Session found for user: ${user.email}")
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
        photoBytes: ByteArray? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, isSuccess = false) }
            val uid = repository.getCurrentUser()?.uid
            if (uid == null) {
                _uiState.update { it.copy(isLoading = false, error = "Bạn cần đăng nhập lại.") }
                return@launch
            }
            
            var photoUrl: String? = null
            if (photoBytes != null) {
                val timestamp = System.currentTimeMillis()
                val randomString = java.util.UUID.randomUUID().toString().take(6)
                val fileName = "${timestamp}_$randomString.jpg"
                val path = "profiles/$uid/$fileName"
                
                // Cần collect kết quả upload trước khi gọi updateProfile
                val uploadResult = repository.uploadImage(path, photoBytes)
                uploadResult.collect { result ->
                    if (result is NetworkResult.Success) {
                        photoUrl = result.data
                    } else if (result is NetworkResult.Error) {
                         // Nếu upload lỗi thì báo lỗi luôn
                         _uiState.update { it.copy(isLoading = false, error = "Upload ảnh thất bại: ${result.message}") }
                         return@collect
                    }
                }
                
                // Nếu có lỗi upload và job đã bị hủy hoặc return thì không tiếp tục
                if (_uiState.value.error != null) return@launch
            }

            if (repository.getCurrentUser()?.uid != uid) return@launch
            repository.updateProfile(name, displayName, location, bio, interests, photoUrl).collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(isLoading = false, user = result.data, isSuccess = true) }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = result.message) }
                    }
                }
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
