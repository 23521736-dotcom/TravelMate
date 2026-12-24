package com.example.travelmate.ui.screen

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripActivity
import com.example.travelmate.domain.model.activityMinute
import com.example.travelmate.ui.theme.*
import kotlinx.coroutines.launch
import com.example.travelmate.util.ImageCompressor
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActivityDialog(
    dayInfo: String,
    tripContext: Trip? = null,
    activity: TripActivity? = null,
    existingActivities: List<TripActivity> = emptyList(),
    canEdit: Boolean = true,
    onDismiss: () -> Unit, 
    onConfirm: (TripActivity, ByteArray?) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(activity?.title ?: "") }
    var time by rememberSaveable { mutableStateOf(activity?.time ?: "09:00 SA") }
    var location by rememberSaveable { mutableStateOf(activity?.location ?: "") }
    var note by rememberSaveable { mutableStateOf(activity?.note ?: "") }
    var timeFixed by rememberSaveable { mutableStateOf(activity?.timeFixed ?: true) }
    var selectedType by rememberSaveable { mutableStateOf(activity?.type ?: "Tham quan") }
    var placeId by rememberSaveable { mutableStateOf(activity?.placeId) }
    var placeName by rememberSaveable { mutableStateOf(activity?.placeName) }
    var province by rememberSaveable { mutableStateOf(activity?.province) }
    var latitude by rememberSaveable { mutableStateOf(activity?.latitude) }
    var longitude by rememberSaveable { mutableStateOf(activity?.longitude) }
    fun draftActivity() = (activity ?: TripActivity()).copy(
        title = title.trim(), time = time.trim(), location = location.trim(), note = note.trim(), type = selectedType, timeFixed = timeFixed,
        placeId = placeId, placeName = placeName, province = province, latitude = latitude, longitude = longitude
    )
    fun clearPlace() { placeId = null; placeName = null; province = null; latitude = null; longitude = null }
    val placeViewModel: com.example.travelmate.ui.viewmodel.ActivityPlaceViewModel = hiltViewModel()
    val placeState by placeViewModel.uiState.collectAsState()
    var showPlacePicker by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tripContext?.id, activity?.id) {
        tripContext?.let { value ->
            val index = existingActivities.indexOfFirst { it.id == activity?.id }
            val preceding = if (activity == null) existingActivities.lastOrNull() else existingActivities.getOrNull(index - 1)
            placeViewModel.open(value, draftActivity(), preceding)
        }
    }
    DisposableEffect(Unit) { onDispose { placeViewModel.close() } }
    LaunchedEffect(time) {
        val minutes = parseTime(time)
        val preceding = existingActivities.filter { it.id != activity?.id && parseTime(it.time) in 0 until minutes }
            .maxByOrNull { parseTime(it.time) }
        placeViewModel.usePreceding(preceding)
    }
    if (showPlacePicker) com.example.travelmate.ui.components.ActivityPlacePicker(
        placeViewModel, selectedType,
        onDismiss = { placeViewModel.close(); showPlacePicker = false },
        onConfirm = { selected ->
            placeId = selected?.id; placeName = selected?.name; province = selected?.province
            latitude = selected?.latitude; longitude = selected?.longitude
            if (selected != null) location = selected.location
            placeViewModel.close(); showPlacePicker = false
        }
    )

    val imageScope = rememberCoroutineScope()
    var preparingImage by remember { mutableStateOf(false) }
    var currentImageUrl by rememberSaveable { mutableStateOf(activity?.imageUrl) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    var selectedImageUri by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    val context = LocalContext.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                selectedImageUri = uri
            }
        }
    )

    val types = listOf(
        "Tham quan" to Icons.Default.Museum,
        "Ăn uống" to Icons.Default.Restaurant,
        "Hoạt động" to Icons.Default.LocalActivity,
        "Di chuyển" to Icons.Default.DirectionsCar,
        "Mua sắm" to Icons.Default.ShoppingBag,
        "Thư giãn" to Icons.Default.BeachAccess,
        "Lưu trú" to Icons.Default.Hotel
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).clip(RoundedCornerShape(28.dp)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(if (activity == null) "Thêm hoạt động" else "Chỉnh sửa hoạt động", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(dayInfo, fontSize = 12.sp, color = GrayText)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.background)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Image picker for activity
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(GrayBackground)
                        .then(if (canEdit) Modifier.clickable { 
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedImageUri != null) {
                        AsyncImage(model = selectedImageUri, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else if (currentImageUrl != null) {
                        AsyncImage(model = currentImageUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = GrayText, modifier = Modifier.size(40.dp))
                            Text("Thêm ảnh hoạt động", color = GrayText, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Text("LOẠI HOẠT ĐỘNG", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GrayText)
                Spacer(modifier = Modifier.height(12.dp))
                
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    types.forEach { pair ->
                        val type = pair.first
                        val icon = pair.second
                        val isSel = selectedType == type
                        Surface(
                            onClick = { if (canEdit) selectedType = type },
                            shape = RoundedCornerShape(20.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) BluePrimary else GrayBorder.copy(alpha = 0.5f)),
                            color = if (isSel) BluePrimary.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (isSel) BluePrimary else GrayText)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(type, fontSize = 12.sp, color = if (isSel) BluePrimary else GrayText, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(timeFixed, { if (canEdit) timeFixed = it }, enabled = canEdit)
                    Text(if (timeFixed) "Giờ cố định" else "Giờ dự kiến, cho phép tối ưu thứ tự", Modifier.padding(start = 8.dp))
                }
                DialogTextField(label = "THỜI GIAN (HH:mm hoặc hh:mm SA/CH)", value = time, onValueChange = { if (canEdit) { time = it; errorMessage = null } }, icon = Icons.Default.AccessTime)
                DialogTextField(label = "TÊN HOẠT ĐỘNG *", value = title, onValueChange = { if (canEdit) title = it }, placeholder = "vd: Tham quan Vịnh Hạ Long")
                DialogTextField(label = "ĐỊA ĐIỂM", value = location, onValueChange = { if (canEdit) { location = it; clearPlace() } }, placeholder = "vd: Vịnh Hạ Long")
                if (canEdit) TextButton(onClick = {
                    tripContext?.let { value ->
                        val minute = parseTime(time)
                        val preceding = existingActivities.filter { it.id != activity?.id && parseTime(it.time) in 0 until minute }.maxByOrNull { parseTime(it.time) }
                        placeViewModel.open(value, draftActivity(), preceding)
                    }
                    showPlacePicker = true
                }) { Text("Chọn địa điểm • " + (placeState.area?.province ?: "Xác định khu vực")) }
                placeName?.let { Text("Đã gắn vị trí: $it", style = MaterialTheme.typography.bodySmall) }
                if (placeState.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                DialogTextField(label = "GHI CHÚ", value = note, onValueChange = { if (canEdit) note = it }, placeholder = "Ghi chú thêm...")

                if (errorMessage != null) {
                    Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }

                Spacer(modifier = Modifier.height(32.dp))
                
                if (canEdit) {
                    Button(
                        onClick = { 
                            if (title.isBlank()) {
                                errorMessage = "Vui lòng nhập tên hoạt động"
                                return@Button
                            }

                            val newTimeMinutes = parseTime(time)
                            if (newTimeMinutes == -1) {
                                errorMessage = "Định dạng giờ không hợp lệ (vd: 09:00 SA)"
                                return@Button
                            }

                            val newActivity = draftActivity().copy(imageUrl = currentImageUrl)
                            val uri = selectedImageUri
                            preparingImage = true
                            imageScope.launch {
                                try {
                                    val imageBytes = uri?.let { ImageCompressor.compressImageUri(context, it) }
                                    if (uri != null && imageBytes == null) {
                                        errorMessage = "Không đọc được ảnh. Vui lòng chọn lại ảnh."
                                    } else onConfirm(newActivity, imageBytes)
                                } finally { preparingImage = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        enabled = !placeState.busy && !preparingImage,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF388E3C)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(if (activity == null) Icons.Default.Add else Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (preparingImage) "Đang xử lý ảnh…" else if (activity == null) "Thêm hoạt động" else "Lưu thay đổi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                } else {
                    Text(text = "Chế độ xem chi tiết", color = GrayText, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}

private fun parseTime(timeStr: String): Int = activityMinute(timeStr) ?: -1

@Composable
private fun DialogTextField(label: String, value: String, onValueChange: (String) -> Unit, placeholder: String = "", icon: ImageVector? = null) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GrayText)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = GrayText, fontSize = 14.sp) },
            trailingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(20.dp), tint = GrayText) } },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = GrayBorder.copy(alpha = 0.5f),
                focusedBorderColor = BluePrimary,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface
            )
        )
    }
}

@Composable
internal fun DeleteTripConfirmDialog(tripName: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red, modifier = Modifier.size(48.dp)) },
        title = { Text(text = "Xóa chuyến đi?", fontWeight = FontWeight.Bold) },
        text = { Text(text = "Hành động này sẽ xóa vĩnh viễn \"$tripName\" và toàn bộ dữ liệu liên quan.") },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = Color.Red), shape = RoundedCornerShape(12.dp)) {
                Text("Xóa")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text("Hủy")
            }
        }
    )
}
