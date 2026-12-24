package com.example.travelmate.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.HotelRateQuote
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayBackground
import com.example.travelmate.ui.theme.GrayText
import com.example.travelmate.ui.viewmodel.HotelStayViewModel
import com.example.travelmate.ui.viewmodel.StayViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StayDetailScreen(
    tripId: String,
    hotelId: String,
    onBackClick: () -> Unit,
    onReserveClick: () -> Unit,
    viewModel: HotelStayViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(tripId, hotelId) { viewModel.loadHotel(tripId, hotelId) }
    var showMap by remember { mutableStateOf(false) }
    var selectedPhoto by remember(hotelId) { mutableStateOf<String?>(null) }
    if (selectedPhoto != null) com.example.travelmate.ui.screen.components.ImageViewerDialog(selectedPhoto!!) { selectedPhoto = null }
    val detail = state.hotelDetails
    val hotel = detail?.hotel
    val images = remember(detail) {
        listOfNotNull(detail?.hotel?.imageUrl) + detail?.imageUrls.orEmpty()
    }.distinct()

    val mapLat = hotel?.latitude
    val mapLng = hotel?.longitude
    val hasMapPoint = mapLat != null && mapLng != null && mapLat.isFinite() && mapLng.isFinite() && mapLat in -90.0..90.0 && mapLng in -180.0..180.0 && (mapLat != 0.0 || mapLng != 0.0)
    if (showMap && hasMapPoint) com.example.travelmate.ui.components.MapToolsDialog(
        target = com.example.travelmate.ui.components.MapPin(hotel!!.id, hotel.name, com.example.travelmate.domain.model.GeoPoint(mapLat!!, mapLng!!)),
        onDismiss = { showMap = false }
    )
    Scaffold(
        containerColor = GrayBackground,
        topBar = {
            TopAppBar(
                title = { Text(hotel?.name ?: "Chi tiết chỗ ở", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp) },
                navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } },
                actions = { IconButton(onClick = { viewModel.loadHotel(tripId, hotelId) }) { Icon(Icons.Default.Refresh, "Tải lại") } }
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                Button(
                    onClick = onReserveClick,
                    enabled = hotel != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) { Text("Lưu vào chuyến đi", fontWeight = FontWeight.Bold) }
            }
        }
    ) { padding ->
        when {
            state.isLoadingDetails && hotel == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BluePrimary)
            }
            hotel == null -> Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(state.detailError ?: "Không tải được thông tin khách sạn.", color = GrayText)
                Button(onClick = { viewModel.loadHotel(tripId, hotelId) }, modifier = Modifier.padding(top = 12.dp)) { Text("Thử lại") }
            }
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 12.dp)
            ) {
                if (images.isNotEmpty()) {
                    AsyncImage(images.first(), hotel.name, Modifier.fillMaxWidth().height(220.dp).clickable { selectedPhoto = images.first() }, contentScale = ContentScale.Crop)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(8.dp)) {
                        items(images.size) { index -> AsyncImage(images[index], "Ảnh ${index + 1}", Modifier.size(90.dp).clickable { selectedPhoto = images[index] }, contentScale = ContentScale.Crop) }
                    }
                } else {
                    Box(Modifier.fillMaxWidth().height(180.dp).background(Color(0xFFE6F0FF)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Hotel, null, tint = BluePrimary, modifier = Modifier.size(50.dp))
                    }
                }
                Column(Modifier.padding(16.dp)) {
                    Text(hotel.name, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, null, tint = Color(0xFFFF9800), modifier = Modifier.size(16.dp))
                        Text(hotel.rating?.let { "${"%.1f".format(Locale.US, it)}/10${hotel.reviewCount?.let { count -> " ($count đánh giá)" }.orEmpty()}" } ?: "Chưa có đánh giá", fontSize = 12.sp, color = GrayText)
                        hotel.type?.let { Text(" • $it", fontSize = 11.sp, color = BluePrimary, modifier = Modifier.padding(start = 5.dp)) }
                        hotel.starRating?.let { Text(" • $it sao", fontSize = 11.sp) }
                    }
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, null, tint = BluePrimary, modifier = Modifier.size(16.dp))
                        Text(hotel.address.ifBlank { "Chưa có địa chỉ" }, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(start = 5.dp))
                    }
                    if (hasMapPoint) androidx.compose.material3.TextButton(onClick = { showMap = true }) { Text("Bản đồ và đường đi") }
                    else Text("Chỗ ở chưa có tọa độ để hiển thị bản đồ.", style = MaterialTheme.typography.bodySmall, color = GrayText, modifier = Modifier.padding(top = 8.dp))
                    val description = remember(detail.description) {
                        detail.description.orEmpty().asReadableHotelDescription()
                    }
                    description.takeIf(String::isNotBlank)?.let {
                        Text(
                            text = it,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = GrayText,
                            modifier = Modifier.padding(top = 14.dp)
                        )
                    }
                    if (detail.amenities.isNotEmpty()) {
                        Text("Tiện nghi", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            detail.amenities.forEach { amenity ->
                                Surface(color = Color(0xFFEAF3FF), shape = RoundedCornerShape(8.dp)) {
                                    Text(amenity, color = BluePrimary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp))
                                }
                            }
                        }
                    }
                    Text("Giá theo điều kiện tìm kiếm", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                    state.criteria?.let { Text("${it.checkIn} → ${it.checkOut} • ${it.rooms} phòng • ${it.adultsPerRoom} người lớn/phòng • ${it.childrenAges.size} trẻ em", fontSize = 11.sp) }
                    Text("Tổng theo báo giá nhà cung cấp. Xem điều kiện thuế/phí trước khi đặt; đây chưa phải xác nhận đặt phòng.", fontSize = 11.sp, color = GrayText)
                    when {
                        state.isLoadingRates -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = BluePrimary)
                            Text("Đang kiểm tra giá và phòng còn", fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(start = 9.dp))
                        }
                        state.ratesError != null -> Text(state.ratesError ?: "Không tải được giá.", color = GrayText, fontSize = 12.sp)
                        state.rates.isEmpty() -> Text("Nhà cung cấp chưa trả về giá phòng cho ngày này.", color = GrayText, fontSize = 12.sp)
                        else -> state.rates.take(6).forEach { rate -> RateCard(rate) }
                    }

                    Text("Đánh giá của khách", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                    if (state.isLoadingReviews) {
                        Text("Đang tải đánh giá…")
                    } else if (state.reviewsError != null) {
                        Text(state.reviewsError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    } else if (state.reviews.isEmpty()) {
                        Text("Chưa có đánh giá để hiển thị.", color = GrayText, fontSize = 12.sp)
                    } else {
                        state.reviews.take(5).forEach { review ->
                            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(review.author ?: "Khách", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        review.score?.let { Text("${"%.1f".format(Locale.US, it)}/10", color = Color(0xFFE58A00), fontSize = 11.sp) }
                                    }
                                    review.title?.let { Text(it, fontWeight = FontWeight.Medium, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp)) }
                                    review.positive?.takeIf(String::isNotBlank)?.let { Text(it, fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(top = 4.dp)) }
                                    review.negative?.takeIf(String::isNotBlank)?.let { Text(it, fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(top = 4.dp)) }
                                }
                            }
                        }
                    }
                    Surface(color = Color(0xFFEAF3FF), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Info, null, tint = BluePrimary, modifier = Modifier.size(18.dp))
                            Text("Lưu vào chuyến đi chỉ tạo shortlist. Chỗ ở chưa được đặt và chưa phát sinh thanh toán.", fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun String.asReadableHotelDescription(): String =
    HtmlCompat.fromHtml(this, HtmlCompat.FROM_HTML_MODE_COMPACT)
        .toString()
        .replace('\u00A0', ' ')
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()

@Composable
private fun RateCard(rate: HotelRateQuote) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(rate.roomName ?: "Phòng theo mức giá khả dụng", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            rate.boardType?.let { Text(it, color = GrayText, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp)) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(rate.totalPrice?.let { "${String.format(Locale.US, "%,.2f", it)} ${rate.currency.orEmpty()}" } ?: "Không có giá", color = BluePrimary, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text(when (rate.refundable) { true -> "Có thể hoàn"; false -> "Không hoàn"; null -> "Chưa rõ điều kiện" }, color = GrayText, fontSize = 10.sp)
            }
            rate.cancellationDeadline?.let { Text("Hạn hủy do nhà cung cấp trả về: $it", fontSize = 10.sp, color = GrayText, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveStayScreen(
    tripId: String,
    hotelId: String,
    onBackClick: () -> Unit,
    onSave: () -> Unit,
    viewModel: StayViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var guests by rememberSaveable(tripId, hotelId) { mutableIntStateOf(2) }
    var rooms by rememberSaveable(tripId, hotelId) { mutableIntStateOf(1) }
    var notes by rememberSaveable(tripId, hotelId) { mutableStateOf("") }
    LaunchedEffect(tripId, hotelId) { viewModel.loadShortlistContext(tripId, hotelId) }
    var initialized by rememberSaveable(tripId, hotelId) { mutableStateOf(false) }
    LaunchedEffect(state.criteria) {
        if (!initialized) state.criteria?.let {
            guests = it.rooms * it.adultsPerRoom + it.childrenAges.size
            rooms = it.rooms
            initialized = true
        }
    }

    Scaffold(
        containerColor = GrayBackground,
        topBar = {
            TopAppBar(
                title = { Text("Lưu chỗ ở", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
                navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } }
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                Button(
                    onClick = { viewModel.saveShortlist(guests, rooms, notes) { success -> if (success) onSave() } },
                    enabled = !state.isSaving && !state.isLoading && state.hotel != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) { Text(if (state.isSaving) "Đang lưu…" else "Lưu vào shortlist", fontWeight = FontWeight.Bold) }
            }
        }
    ) { padding ->
        when {
            state.isLoading && state.hotel == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BluePrimary)
            }
            state.hotel == null -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(state.error ?: "Không tải được chỗ ở.", color = GrayText)
                Button(onClick = { viewModel.loadShortlistContext(tripId, hotelId) }, modifier = Modifier.padding(top = 12.dp)) { Text("Thử lại") }
            }
            else -> Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        state.hotel?.hotel?.imageUrl?.let { image ->
                            AsyncImage(image, null, Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                        } ?: Surface(color = Color(0xFFE6F0FF), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Default.Hotel, null, tint = BluePrimary, modifier = Modifier.padding(16.dp))
                        }
                        Column(Modifier.padding(start = 11.dp)) {
                            Text(state.hotel?.hotel?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(state.hotel?.hotel?.address.orEmpty(), fontSize = 11.sp, color = GrayText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                FormSectionTitle("NGÀY LƯU TRÚ")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StayDateCard("Nhận phòng", state.criteria?.checkIn?.let(::stayDateMillis) ?: state.trip?.startDate, Modifier.weight(1f))
                    StayDateCard("Trả phòng", state.criteria?.checkOut?.let(::stayDateMillis) ?: state.trip?.endDate, Modifier.weight(1f))
                }
                Text("Ngày theo điều kiện tìm kiếm đã chọn; nếu chưa chỉnh thì dùng lịch chuyến đi.", fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp))
                state.criteria?.childrenAges?.takeIf { it.isNotEmpty() }?.let { Text("Tuổi trẻ em: ${it.joinToString()}", fontSize = 11.sp) }
                FormSectionTitle("SỐ KHÁCH VÀ PHÒNG")
                StayCounterRow(Icons.Default.Group, "Khách", guests, { if (guests > 1) guests-- }, { guests = (guests + 1).coerceAtMost(32) })
                StayCounterRow(Icons.Default.MeetingRoom, "Phòng", rooms, { if (rooms > 1) rooms-- }, { rooms = (rooms + 1).coerceAtMost(8) })
                FormSectionTitle("GHI CHÚ")
                OutlinedTextField(value = notes, onValueChange = { notes = it.take(1000) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Ghi chú về chỗ ở này") }, minLines = 3)
                Surface(color = Color(0xFFEAF3FF), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Info, null, tint = BluePrimary, modifier = Modifier.size(18.dp))
                        Text("Đây là shortlist để theo dõi trong chuyến đi. Chưa có đặt phòng, mã xác nhận hay thanh toán.", fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)) }
            }
        }
    }
}

@Composable
private fun FormSectionTitle(text: String) {
    Text(text, color = GrayText, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
}

private fun stayDateMillis(value: String): Long = java.time.LocalDate.parse(value).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
private fun StayDateCard(label: String, timestamp: Long?, modifier: Modifier) {
    Surface(modifier, color = Color.White, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE7EBF5))) {
        Column(Modifier.padding(11.dp)) {
            Text(label, fontSize = 10.sp, color = GrayText)
            Text(timestamp?.takeIf { it > 0 }?.let { SimpleDateFormat("dd MMM yyyy", Locale("vi", "VN")).format(Date(it)) } ?: "Chưa đặt ngày", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
private fun StayCounterRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int, onDecrease: () -> Unit, onIncrease: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = BluePrimary, modifier = Modifier.size(18.dp))
        Text(label, modifier = Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.sp)
        IconButton(onClick = onDecrease) { Text("−", color = BluePrimary, fontSize = 21.sp) }
        Text("$count", fontWeight = FontWeight.Bold)
        IconButton(onClick = onIncrease) { Text("+", color = BluePrimary, fontSize = 21.sp) }
    }
}
