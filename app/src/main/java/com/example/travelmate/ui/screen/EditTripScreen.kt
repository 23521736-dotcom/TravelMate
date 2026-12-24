package com.example.travelmate.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.ui.theme.*
import com.example.travelmate.ui.viewmodel.TripDetailViewModel
import com.example.travelmate.ui.screen.components.DetailCard
import com.example.travelmate.ui.screen.components.StatusChip
import com.example.travelmate.ui.screen.components.showDatePicker

import androidx.compose.ui.platform.LocalContext
import kotlinx.serialization.json.Json
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.SaveReceipt
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTripScreen(
    tripId: String,
    onCloseClick: () -> Unit,
    onSaveClick: () -> Unit,
    viewModel: TripDetailViewModel = hiltViewModel(),
    stayViewModel: com.example.travelmate.ui.viewmodel.StayViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val trip = uiState.trip
    val stayState by stayViewModel.uiState.collectAsState()
    val context = LocalContext.current

    // Permission check
    val isOwner = remember(uiState.currentUserMember) {
        uiState.currentUserMember?.role == com.example.travelmate.domain.model.TripMember.ROLE_OWNER
    }
    val canEdit = remember(uiState.currentUserMember) {
        val role = uiState.currentUserMember?.role
        role == com.example.travelmate.domain.model.TripMember.ROLE_OWNER || 
        role == com.example.travelmate.domain.model.TripMember.ROLE_EDITOR
    }

    LaunchedEffect(tripId) {
        viewModel.getTrip(tripId)
        stayViewModel.observe(tripId)
    }

    var tripName by rememberSaveable(tripId) { mutableStateOf("") }
    var destination by rememberSaveable(tripId) { mutableStateOf("") }
    var budget by rememberSaveable(tripId) { mutableStateOf("") }
    var status by rememberSaveable(tripId) { mutableStateOf("upcoming") }
    var description by rememberSaveable(tripId) { mutableStateOf("") }
    var startDate by rememberSaveable(tripId) { mutableStateOf("") }
    var endDate by rememberSaveable(tripId) { mutableStateOf("") }
    var errorMessage by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    
    var showWarningDialog by rememberSaveable(tripId) { mutableStateOf(false) }
    var lostDaysCount by rememberSaveable(tripId) { mutableIntStateOf(0) }
    var lostActivitiesCount by rememberSaveable(tripId) { mutableIntStateOf(0) }

    var initialSignature by rememberSaveable(tripId) { mutableStateOf("") }
    var originalTripJson by rememberSaveable(tripId) { mutableStateOf("") }
    val originalTrip = remember(originalTripJson) {
        originalTripJson.takeIf(String::isNotEmpty)?.let { Json.decodeFromString(Trip.serializer(), it) }
    }
    val saveFinished: (SaveReceipt) -> Unit = { receipt ->
        if (receipt == SaveReceipt.Pending) android.widget.Toast.makeText(context, "Đã lưu trên thiết bị. Chờ đồng bộ.", android.widget.Toast.LENGTH_SHORT).show()
        onSaveClick()
    }
    val serverSignature = trip?.let { listOf(it.name, it.destination, it.budgetAmount, it.status, it.description, it.startDate, it.endDate, it.visibility).toString() }.orEmpty()
    var outsideStays by rememberSaveable(tripId) { mutableIntStateOf(0) }
    var initialized by rememberSaveable(tripId) { mutableStateOf(false) }
    var visibility by rememberSaveable(tripId) { mutableStateOf("private") }
    LaunchedEffect(trip, initialized) {
        if (!initialized) trip?.let {
            initialized = true
            originalTripJson = Json.encodeToString(Trip.serializer(), it.copy(galleryUrls = emptyList()))
            initialSignature = serverSignature
            visibility = it.visibility
            tripName = it.name
            destination = it.destination
            budget = it.budgetAmount.toString()
            status = it.status
            description = it.description
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
            startDate = if (it.startDate > 0) sdf.format(Date(it.startDate)) else ""
            endDate = if (it.endDate > 0) sdf.format(Date(it.endDate)) else ""
        }
    }

    var discard by rememberSaveable(tripId) { mutableStateOf(false) }
    val dirty = initialized && trip?.let { tripName != it.name || destination != it.destination || budget != it.budgetAmount.toString() || description != it.description || visibility != it.visibility ||
        startDate != SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(it.startDate)) || endDate != SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(it.endDate)) || (status == "cancelled") != (it.status == "cancelled") } == true
    fun closeEditor() { if (dirty) discard = true else onCloseClick() }
    BackHandler { closeEditor() }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Bỏ thay đổi chưa lưu?") },
        text = { Text("Nội dung đang nhập sẽ không được lưu.") }, confirmButton = { TextButton(onClick = onCloseClick) { Text("Bỏ thay đổi") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Tiếp tục sửa") } })
    if (showWarningDialog) {
        AlertDialog(
            onDismissRequest = { showWarningDialog = false },
            title = { Text("Cảnh báo mất dữ liệu") },
            text = { Text("Có $lostDaysCount ngày với $lostActivitiesCount hoạt động bị bỏ khỏi lịch mới. Có $outsideStays chỗ ở nằm ngoài ngày chuyến; các chỗ ở này được giữ lại để bạn chỉnh riêng. Tiếp tục lưu?") },
            confirmButton = {
                Button(
                    onClick = {
                        performUpdate(originalTrip, tripName, destination, budget, status, description, startDate, endDate, viewModel, saveFinished, visibility)
                        showWarningDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Tiếp tục")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWarningDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Chỉnh sửa chuyến đi", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            IconButton(
                onClick = { closeEditor() },
                modifier = Modifier.clip(CircleShape).background(GrayBackground)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = GrayBorder)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            if (initialized && initialSignature != serverSignature) {
                Text("Chuyến đi vừa được cập nhật ở nơi khác. Bản đang nhập được giữ lại; kiểm tra trước khi lưu.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { initialized = false }) { Text("Nạp lại dữ liệu mới") }
            }
            EditField(label = "TÊN CHUYẾN ĐI", value = tripName, onValueChange = { tripName = it })
            EditField(label = "ĐIỂM ĐẾN", value = destination, onValueChange = { destination = it })
            EditField(label = "NGÂN SÁCH (${trip?.currency ?: "VND"})", value = budget, onValueChange = { budget = it })

            Text(text = "CHẾ ĐỘ HIỂN THỊ", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val visOptions = listOf(
                    com.example.travelmate.domain.model.Trip.VISIBILITY_PRIVATE to "Riêng tư",
                    com.example.travelmate.domain.model.Trip.VISIBILITY_LINK to "Qua link",
                    com.example.travelmate.domain.model.Trip.VISIBILITY_PUBLIC to "Công khai"
                )
                visOptions.forEach { (value, label) ->
                    StatusChip(label, visibility == value) {
                        if (isOwner) {
                            visibility = value
                        }
                    }
                }
            }

            if (trip?.visibility != com.example.travelmate.domain.model.Trip.VISIBILITY_PRIVATE) {
                Text(text = "CHIA SẺ", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                DetailCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "Mã mời: ", fontWeight = FontWeight.Bold)
                            Text(text = trip?.inviteCode ?: "---", color = BluePrimary)
                        }
                        Text(text = "Link chia sẻ: travelmate://join?token=${trip?.shareToken}", fontSize = 11.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val sdfDate = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false } }
                val minEndDate = remember(startDate) {
                    try {
                        if (startDate.isNotEmpty()) {
                            val startTime = sdfDate.parse(startDate)?.time ?: 0L
                            startTime
                        } else 0L
                    } catch (_: Exception) { 0L }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text("NGÀY BẮT ĐẦU", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(bottom = 8.dp))
                    OutlinedButton(
                        onClick = { showDatePicker(context, null) { startDate = it } },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(startDate.ifEmpty { "DD/MM/YYYY" }, color = if (startDate.isEmpty()) GrayText else MaterialTheme.colorScheme.onSurface)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("NGÀY KẾT THÚC", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(bottom = 8.dp))
                    OutlinedButton(
                        onClick = { showDatePicker(context, if (minEndDate > 0) minEndDate else null) { endDate = it } },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(endDate.ifEmpty { "DD/MM/YYYY" }, color = if (endDate.isEmpty()) GrayText else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Text(text = "TRẠNG THÁI", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 2
            ) {
                StatusChip("Tự động theo ngày", status != "cancelled") { status = "auto" }
                StatusChip("Đã hủy", status == "cancelled") { status = "cancelled" }
            }

            Text(text = "MÔ TẢ", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                minLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = GrayBorder,
                    focusedBorderColor = BluePrimary
                )
            )

            errorMessage?.let {
                Text(
                    text = it,
                    color = Color.Red,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }

        // Save Button
        if (canEdit) {
            Button(
                onClick = {
                    if (tripName.isBlank() || destination.isBlank()) { errorMessage = "Nhập tên và điểm đến."; return@Button }
                    val budgetValue = budget.replace(',', '.').toDoubleOrNull()
                    if (budgetValue == null || !budgetValue.isFinite() || budgetValue < 0) { errorMessage = "Ngân sách phải là số hợp lệ không âm."; return@Button }
                    if (trip != null) {
                        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
                        val newStart = try { sdf.parse(startDate)?.time ?: 0L } catch (e: Exception) { 0L }
                        val newEnd = try { sdf.parse(endDate)?.time ?: 0L } catch (e: Exception) { 0L }
                        
                        if (newStart > 0 && newEnd > 0) {
                            if (newEnd < newStart) {
                                errorMessage = "Ngày kết thúc phải sau ngày bắt đầu"
                                return@Button
                            }
                            errorMessage = null

                            val diff = newEnd - newStart
                            val newDuration = (diff / (1000 * 60 * 60 * 24)).toInt() + 1
                            
                            outsideStays = stayState.stays.count { it.checkInAt < newStart || it.checkOutAt > newEnd }
                            lostDaysCount = 0; lostActivitiesCount = 0
                            if (newDuration < trip.durationDays) {
                                var lostDays = 0
                                var lostActs = 0
                                for (i in newDuration until trip.itinerary.size) {
                                    val day = trip.itinerary[i]
                                    if (day.activities.isNotEmpty()) {
                                        lostDays++
                                        lostActs += day.activities.size
                                    }
                                }
                                
                                if (lostActs > 0) {
                                    lostDaysCount = lostDays
                                    lostActivitiesCount = lostActs
                                    showWarningDialog = true
                                    return@Button
                                }
                            }
                            if (outsideStays > 0) { showWarningDialog = true; return@Button }
                        }
                        
                        performUpdate(originalTrip, tripName, destination, budget, status, description, startDate, endDate, viewModel, saveFinished, visibility)
                    }
                },
                enabled = !uiState.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "Lưu thay đổi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        } else {
            Text(
                text = "Bạn không có quyền chỉnh sửa thông tin chuyến đi này.",
                color = Color.Red,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp)
            )
        }
    }
}

private fun performUpdate(
    trip: com.example.travelmate.domain.model.Trip?,
    name: String,
    dest: String,
    budget: String,
    status: String,
    desc: String,
    start: String,
    end: String,
    viewModel: TripDetailViewModel,
    onSuccess: (SaveReceipt) -> Unit,
    visibility: String
) {
    if (trip == null) return
    
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
    fun dateOrOriginal(text: String, original: Long): Long =
        if (original > 0 && text == sdf.format(Date(original))) original
        else sdf.parse(text)?.time ?: error("Ngày chuyến đi không hợp lệ.")
    val newStart = dateOrOriginal(start, trip.startDate)
    val newEnd = dateOrOriginal(end, trip.endDate)
    val changedDates = trip.startDate != newStart || trip.endDate != newEnd
    val zone = ZoneId.systemDefault()
    val first = Instant.ofEpochMilli(newStart).atZone(zone).toLocalDate()
    val last = Instant.ofEpochMilli(newEnd).atZone(zone).toLocalDate()
    val newDuration = if (changedDates) ChronoUnit.DAYS.between(first, last).toInt() + 1 else trip.durationDays
    val newItinerary = if (changedDates) List(newDuration) { index ->
        com.example.travelmate.domain.model.ItineraryDay(
            dayNumber = index + 1,
            date = first.plusDays(index.toLong()).atStartOfDay(zone).toInstant().toEpochMilli(),
            activities = trip.itinerary.getOrNull(index)?.activities.orEmpty()
        )
    } else trip.itinerary

    val updatedTrip = trip.copy(
        name = name,
        destination = dest,
        destinationId = if (dest == trip.destination) trip.destinationId else "",
        destinationProvince = if (dest == trip.destination) trip.destinationProvince else "",
        destinationLatitude = if (dest == trip.destination) trip.destinationLatitude else null,
        destinationLongitude = if (dest == trip.destination) trip.destinationLongitude else null,
        budgetAmount = budget.replace(',', '.').toDoubleOrNull() ?: 0.0,
        visibility = visibility,
        status = if (status == "cancelled") "cancelled" else com.example.travelmate.domain.model.calendarTripStatus(newStart, newEnd) ?: "upcoming",
        description = desc,
        startDate = newStart,
        endDate = newEnd,
        durationDays = newDuration,
        itinerary = newItinerary
    )
    
    viewModel.updateTrip(trip, updatedTrip, onSuccess)
}

@Composable
fun EditField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        Text(text = label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(bottom = 8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = GrayBorder,
                focusedBorderColor = BluePrimary
            )
        )
    }
}
