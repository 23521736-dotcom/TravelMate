package com.example.travelmate.ui.state

import com.example.travelmate.domain.model.User

data class AuthUiState(
    val isLoading: Boolean = false,
    val isCheckingSession: Boolean = true,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val avatarQueued: Boolean = false,
    val user: User? = null,
    val isResetEmailRequested: Boolean = false,
    val isAwaitingEmailVerification: Boolean = false,
    val isFirstTime: Boolean = false,
)
