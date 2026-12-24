package com.example.travelmate.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.travelmate.ui.theme.*
import com.example.travelmate.ui.viewmodel.ReviewViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriteReviewScreen(
    destinationId: String,
    reviewId: String? = null,
    onBackClick: () -> Unit,
    onSuccess: () -> Unit,
    viewModel: ReviewViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    
    var rating by rememberSaveable(destinationId, reviewId) { mutableFloatStateOf(0f) }
    var comment by remember { mutableStateOf("") }
    var selectedImageStrings by rememberSaveable(destinationId, reviewId) { mutableStateOf(listOf<String>()) }
    val selectedImages = selectedImageStrings.map(Uri::parse)
    var selectionMessage by remember { mutableStateOf<String?>(null) }
    var initialized by rememberSaveable(destinationId, reviewId) { mutableStateOf(false) }
    LaunchedEffect(reviewId) { reviewId?.let(viewModel::loadReview) }
    LaunchedEffect(uiState.editingReview?.id) {
        if (!initialized) uiState.editingReview?.let { rating = it.rating; comment = it.comment; initialized = true }
    }
    
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        uris.forEach { uri -> runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        val capacity = (10 - uiState.editingReview?.imageUrls.orEmpty().size).coerceAtLeast(0)
        val combined = (selectedImageStrings + uris.map(Uri::toString)).distinct()
        selectionMessage = if (combined.size > capacity) "Mỗi đánh giá tối đa 10 ảnh, kể cả ảnh đã đăng." else null
        selectedImageStrings = combined.take(capacity)
    }

    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            if (uiState.savedPending) android.widget.Toast.makeText(context, "Đã lưu trên máy, đang chờ đồng bộ đánh giá.", android.widget.Toast.LENGTH_LONG).show()
            onSuccess()
            viewModel.resetState()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (reviewId == null) "Viết đánh giá" else "Sửa đánh giá", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = BluePrimary)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.White)
            )
        },
        bottomBar = {
            Button(
                onClick = {
                    viewModel.submitReviewWithUris(context, destinationId, rating, comment, selectedImages)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                enabled = !uiState.isLoading && rating > 0 && (reviewId == null || uiState.editingReview != null)
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (reviewId == null) "Đăng đánh giá" else "Lưu thay đổi", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "Your rating", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = GrayText)
            Spacer(modifier = Modifier.height(16.dp))
            
            // Rating Stars
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { index ->
                    val isSelected = index <= rating
                    IconButton(onClick = { rating = index.toFloat() }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = null,
                            tint = if (isSelected) Color(0xFFFBC02D) else GrayBorder,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }
            
            val ratingText = when (rating.toInt()) {
                5 -> "EXCELLENT"
                4 -> "GOOD"
                3 -> "AVERAGE"
                2 -> "POOR"
                1 -> "TERRIBLE"
                else -> ""
            }
            if (ratingText.isNotEmpty()) {
                Text(text = ratingText, color = BluePrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(32.dp))

            OutlinedTextField(
                value = comment,
                onValueChange = { if (it.length <= 500) comment = it },
                modifier = Modifier.fillMaxWidth().height(150.dp),
                placeholder = { Text("Write your review here...", color = GrayText) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BluePrimary,
                    unfocusedBorderColor = GrayBorder.copy(alpha = 0.5f)
                )
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                Text(text = "${comment.length}/500", fontSize = 11.sp, color = GrayText)
            }

            Spacer(modifier = Modifier.height(32.dp))

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Add photos", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.weight(1f))
                Text(text = "${selectedImages.size}/10", fontSize = 12.sp, color = GrayText)
            }
            
            Spacer(modifier = Modifier.height(16.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Surface(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.size(100.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = GrayBackground,
                        border = BorderStroke(1.dp, GrayBorder.copy(alpha = 0.5f))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = BluePrimary)
                            Text("Thêm ảnh", fontSize = 12.sp, color = BluePrimary)
                        }
                    }
                }
                
                items(uiState.editingReview?.imageUrls.orEmpty()) { url ->
                    AsyncImage(url, "Ảnh đã đăng, được giữ khi lưu lại", Modifier.size(100.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                }
                items(selectedImages) { uri ->
                    Box(modifier = Modifier.size(100.dp)) {
                        AsyncImage(
                            model = uri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                        IconButton(
                            onClick = { selectedImageStrings = selectedImageStrings - uri.toString() },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            
            selectionMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (uiState.error != null) {
                Text(text = uiState.error!!, color = Color.Red, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}
