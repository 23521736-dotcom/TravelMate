package com.example.travelmate.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.Category
import com.example.travelmate.domain.model.User
import com.example.travelmate.ui.theme.*
import com.example.travelmate.ui.viewmodel.AuthViewModel
import com.example.travelmate.ui.viewmodel.ProfileStatsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ProfileScreen(
    onEditProfileClick: () -> Unit,
    onWishlistClick: () -> Unit,
    onMyReviewsClick: () -> Unit,
    onPhotoLibraryClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    onLogoutClick: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
    statsViewModel: ProfileStatsViewModel = hiltViewModel(),
    onTripsClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val homeUiState by statsViewModel.uiState.collectAsStateWithLifecycle()
    val user = uiState.user

    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showCccdScanner by remember { mutableStateOf(false) }

    if (showCccdScanner) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showCccdScanner = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.example.travelmate.ui.screen.cccd.CccdScannerScreen(
                onDismiss = { showCccdScanner = false }
            )
        }
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isLoading = uiState.isLoading,
            error = uiState.error,
            onDismiss = { 
                showChangePasswordDialog = false
                viewModel.clearSuccessState()
            },
            onConfirm = { old, new ->
                viewModel.changePassword(old, new)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        // Header with Gradient
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(BlueHeader, PurplePrimary)
                    )
                )
                .padding(top = 48.dp, bottom = 24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Profile Image Placeholder
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.2f))
                        .border(2.dp, Color.White, RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (user?.photoUrl != null) {
                        AsyncImage(
                            model = user.photoUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = user?.fullName?.firstOrNull()?.toString() ?: "U",
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 8.dp, y = 8.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = BluePrimary, modifier = Modifier.size(16.dp))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = user?.displayName ?: user?.fullName ?: "Guest User",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                if (user?.displayName != null) {
                    Text(
                        text = user.fullName ?: "",
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                Text(
                    text = user?.email ?: "",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 2.dp)
                )
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                    Text(text = " ${user?.location ?: "Hà Nội, Việt Nam"}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onEditProfileClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Edit Profile", fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Stats Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.1f))
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatItem(number = homeUiState.totalTrips?.toString() ?: "—", label = "Chuyến đi")
                    StatItem(number = homeUiState.upcomingTrips?.toString() ?: "—", label = "Sắp đi")
                    StatItem(
                        number = homeUiState.totalReviews?.toString() ?: "—",
                        label = "Đánh giá",
                        modifier = Modifier.clickable { onMyReviewsClick() }
                    )
                }
                val spending = homeUiState.spent
                Text(
                    text = if (spending == null) { if (homeUiState.hasError) "Chưa tải được chi tiêu" else "Đang tải chi tiêu…" } else if (spending.isEmpty()) "Chưa ghi nhận chi tiêu" else
                        "Đã chi: " + spending.entries.joinToString(" · ") { (currency, amount) ->
                            "${java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("vi-VN")).format(amount)} $currency"
                        },
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp), textAlign = TextAlign.Center
                )
                if (homeUiState.hasError) Text("Chưa tải đủ thống kê. Vào lại Hồ sơ để thử lại.", color = Color.White, fontSize = 12.sp)
            }
        }

        Column(modifier = Modifier.padding(24.dp)) {

            // CCCD information is read and stored from its front-side QR code.
            if (!user?.cccdNumber.isNullOrBlank()) {
                Text(text = "Thông tin CCCD", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(12.dp))
                CccdReadCard(user = user, onRescanClick = { showCccdScanner = true })
                Spacer(modifier = Modifier.height(24.dp))
            } else {
                MenuItem(icon = Icons.Default.QrCodeScanner, title = "Quét mã QR CCCD", onClick = {
                    showCccdScanner = true
                })
            }

            // Recent Trips Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Chuyến đi gần đây", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = onTripsClick) {
                    Text(text = "Xem tất cả", fontSize = 12.sp, color = BluePrimary, fontWeight = FontWeight.Bold)
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            if (homeUiState.totalTrips == null) {
                Text(text = if (homeUiState.hasError) "Chưa tải được danh sách chuyến đi" else "Đang tải chuyến đi…", color = GrayText)
            } else if (homeUiState.totalTrips == 0) {
                Text(text = "Chưa có chuyến đi nào", color = GrayText, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                Text(text = "Bạn có ${homeUiState.totalTrips} chuyến đi trong danh sách.", color = GrayText, fontSize = 14.sp)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Travel Interests
            Text(text = "Sở thích du lịch", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(12.dp))
            
            OptFlowRow(modifier = Modifier.fillMaxWidth()) {
                if (user?.interests?.isEmpty() == true) {
                    Text(text = "Chưa có sở thích nào", color = GrayText, fontSize = 14.sp)
                } else {
                    user?.interests?.forEach { category ->
                        InterestChip(icon = category.icon, text = category.displayName)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Menu Items
            MenuItem(icon = Icons.Default.Lock, title = "Đổi mật khẩu", onClick = {
                showChangePasswordDialog = true
            })
            MenuItem(icon = Icons.Default.Favorite, title = "Danh sách yêu thích", onClick = onWishlistClick)
            MenuItem(icon = Icons.Default.PhotoLibrary, title = "Thư viện ảnh", onClick = onPhotoLibraryClick)
            MenuItem(icon = Icons.Default.RateReview, title = "Đánh giá của tôi", onClick = onMyReviewsClick)
            MenuItem(icon = Icons.Default.Settings, title = "Cài đặt", onClick = onSettingsClick)
            MenuItem(icon = Icons.Default.Logout, title = "Đăng xuất", onClick = {
                viewModel.logout()
                onLogoutClick()
            }, isLast = true)
        }
    }
}

@Composable
fun CccdReadCard(user: User, onRescanClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFFF0F9FF),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BluePrimary.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFFE8F5E9),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Đã quét mã QR CCCD",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32)
                        )
                    }
                }

                TextButton(onClick = onRescanClick) {
                    Text(text = "Quét lại ↗", fontSize = 12.sp, color = BluePrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column {
                Text(
                    text = user.cccdFullName ?: user.fullName ?: "Công dân Việt Nam",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Số CCCD: ${user.cccdNumber ?: "---"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = BluePrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Ngày sinh: ${user.cccdDob ?: "---"} • Giới tính: ${user.cccdGender ?: "---"}",
                    fontSize = 11.sp,
                    color = GrayText
                )
            }

            if (!user.cccdAddress.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = BluePrimary.copy(alpha = 0.15f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Địa chỉ: ${user.cccdAddress}",
                    fontSize = 11.sp,
                    color = GrayText,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ChangePasswordDialog(
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(text = "Đổi mật khẩu", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                
                OutlinedTextField(
                    value = oldPassword,
                    onValueChange = { oldPassword = it },
                    label = { Text("Mật khẩu cũ") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("Mật khẩu mới") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Xác nhận mật khẩu mới") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                
                if (error != null) {
                    Text(text = error, color = Color.Red, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(
                    onClick = { onConfirm(oldPassword, newPassword) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isLoading && oldPassword.isNotEmpty() && newPassword.isNotEmpty() && newPassword == confirmPassword
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                    } else {
                        Text("Xác nhận")
                    }
                }
            }
        }
    }
}

@Composable
fun StatItem(number: String, label: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(text = number, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(text = label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun InterestChip(icon: String, text: String) {
    Surface(
        modifier = Modifier.padding(end = 8.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, GrayBorder.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = icon, fontSize = 14.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun MenuItem(icon: ImageVector, title: String, onClick: () -> Unit, isLast: Boolean = false) {
    Column(modifier = Modifier.clickable { onClick() }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = GrayText, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = title, modifier = Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = GrayText)
        }
        if (!isLast) {
            HorizontalDivider(color = GrayBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptFlowRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.Start,
        maxItemsInEachRow = 3,
        content = { content() }
    )
}
