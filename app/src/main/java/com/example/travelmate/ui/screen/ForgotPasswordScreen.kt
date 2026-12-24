package com.example.travelmate.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.ui.screen.components.AuthButton
import com.example.travelmate.ui.screen.components.AuthHeader
import com.example.travelmate.ui.screen.components.AuthTextField
import com.example.travelmate.ui.theme.GreenHeader
import com.example.travelmate.ui.viewmodel.AuthViewModel

@Composable
fun ForgotPasswordScreen(
    onBackClick: () -> Unit,
    onLoginClick: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var email by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AuthHeader(
            title = "Quên mật khẩu",
            subtitle = "Đặt lại mật khẩu qua email",
            backgroundColor = GreenHeader,
            onBackClick = onBackClick,
            showLogo = false
        )
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.isResetEmailRequested) {
                Text("Nếu email này đã có tài khoản, bạn sẽ nhận được liên kết đặt lại mật khẩu. Hãy kiểm tra cả thư rác.")
                AuthButton(text = "Về đăng nhập", onClick = onLoginClick)
                TextButton(onClick = viewModel::resetState) { Text("Dùng email khác") }
            } else {
                AuthTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "Email",
                    placeholder = "name@example.com",
                    leadingIcon = Icons.Default.Email,
                    keyboardType = KeyboardType.Email
                )
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = { viewModel.forgotPassword(email) },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (state.isLoading) "Đang gửi…" else "Gửi liên kết đặt lại") }
            }
        }
    }
}
