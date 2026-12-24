package com.example.travelmate.ui.screen
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.HotelSummary
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayText
import com.example.travelmate.ui.viewmodel.HotelStayViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StaySearchScreen(
    tripId: String,
    onBackClick: () -> Unit,
    onPlaceClick: (String) -> Unit,
    viewModel: HotelStayViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var selectedType by rememberSaveable(tripId) { mutableStateOf("Tất cả") }
    var radiusKm by rememberSaveable(tripId) { mutableStateOf(3) }
    var mapMode by rememberSaveable(tripId) { mutableStateOf(false) }
    var compareMap by rememberSaveable(tripId) { mutableStateOf(false) }
    var editCriteria by rememberSaveable(tripId) { mutableStateOf(false) }
    var editCenter by rememberSaveable(tripId) { mutableStateOf(false) }
    var sort by rememberSaveable(tripId) { mutableIntStateOf(0) }
    var showFilters by rememberSaveable(tripId) { mutableStateOf(false) }
    var minScore by rememberSaveable(tripId) { mutableStateOf(0.0) }
    var minStars by rememberSaveable(tripId) { mutableStateOf(0.0) }
    var maxPrice by rememberSaveable(tripId) { mutableStateOf<Double?>(null) }
    if (showFilters) com.example.travelmate.ui.components.StayFilterDialog(minScore, minStars, maxPrice, state.criteria?.currency.orEmpty(), { showFilters = false }) { score, stars, price ->
        minScore = score; minStars = stars; maxPrice = price; showFilters = false
    }
    var selectedMapId by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    var draftCenter by remember { mutableStateOf<com.example.travelmate.domain.model.GeoPoint?>(null) }
    val placeViewModel: com.example.travelmate.ui.viewmodel.ActivityPlaceViewModel = hiltViewModel()
    if (editCriteria) state.criteria?.let { criteria ->
        com.example.travelmate.ui.components.StaySearchCriteriaDialog(criteria, { editCriteria = false }) { viewModel.applyCriteria(it); editCriteria = false }
    }
    if (editCenter) com.example.travelmate.ui.components.ActivityPlacePicker(
        placeViewModel, "Stay",
        onDismiss = { placeViewModel.close(); editCenter = false },
        onConfirm = { selected ->
            selected?.let { viewModel.chooseCenter(it, radiusKm) }
            placeViewModel.close(); editCenter = false
        }
    )

    LaunchedEffect(tripId) { viewModel.searchForTrip(tripId, radiusKm) }

    val hotels = remember(state.hotels, selectedType, sort, state.center, state.listRates, minScore, minStars, maxPrice) {
        val filtered = if (selectedType == "Tất cả") state.hotels
        else state.hotels.filter { hotel ->
            val type = hotel.type.orEmpty()
            if (selectedType == "Hotel") type.contains("hotel", ignoreCase = true) && !type.contains("hostel", ignoreCase = true)
            else type.contains(selectedType, ignoreCase = true)
        }
        val matches = filtered.filter { hotel -> (minScore == 0.0 || (hotel.rating ?: -1.0) >= minScore) &&
            (minStars == 0.0 || (hotel.starRating ?: -1.0) >= minStars) && (maxPrice == null || (state.listRates[hotel.id]?.totalPrice ?: Double.MAX_VALUE) <= maxPrice!!) }
        when (sort) {
            1 -> matches.sortedBy { hotel -> hotelDistance(hotel, state.center) ?: Double.MAX_VALUE }
            2 -> matches.sortedBy { state.listRates[it.id]?.totalPrice ?: Double.MAX_VALUE }
            3 -> matches.sortedByDescending { it.rating ?: -1.0 }
            else -> matches
        }
    }
    val hotelPins = remember(hotels) { hotels.mapNotNull { hotel ->
        val lat = hotel.latitude ?: return@mapNotNull null
        val lng = hotel.longitude ?: return@mapNotNull null
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0 || (lat == 0.0 && lng == 0.0)) return@mapNotNull null
        com.example.travelmate.ui.components.MapPin(hotel.id, hotel.name, com.example.travelmate.domain.model.GeoPoint(lat, lng), (hotels.indexOf(hotel) + 1).toString())
    } }
    if (compareMap && hotelPins.isNotEmpty()) com.example.travelmate.ui.components.MapToolsDialog(
        target = hotelPins.first(), onDismiss = { compareMap = false }, candidates = hotelPins.take(10)
    )
    val dates = state.trip?.let { trip ->
        if (trip.startDate > 0L && trip.endDate > trip.startDate) {
            val formatter = SimpleDateFormat("dd/MM", Locale("vi", "VN"))
            "${formatter.format(Date(trip.startDate))} – ${formatter.format(Date(trip.endDate))}"
        } else ""
    }.orEmpty()

    Scaffold(containerColor = Color(0xFFF7F8FD), topBar = {
        Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
            Row(
                Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
                Column(Modifier.weight(1f)) {
                    Text("Tìm chỗ ở", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        listOf(state.locationLabel, dates).filter(String::isNotBlank).joinToString(" • "),
                        fontSize = 11.sp,
                        color = GrayText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { viewModel.searchForTrip(tripId, radiusKm, forceRefresh = true) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Tìm lại", tint = BluePrimary)
                }
                Surface(color = BluePrimary, shape = CircleShape, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.weight(1f).clickable(enabled = state.trip != null) { state.trip?.let { placeViewModel.open(it, null, null); editCenter = true } },
                    color = Color.White,
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, Color(0xFFE7EBF5))
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, null, tint = BluePrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(state.locationLabel.ifBlank { "Địa điểm chuyến đi" }, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        val nextRadius = if (radiusKm == 3) 5 else if (radiusKm == 5) 10 else 3
                        radiusKm = nextRadius
                        viewModel.searchForTrip(tripId, nextRadius)
                    },
                    label = { Text("Trong $radiusKm km", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Tune, null, modifier = Modifier.size(14.dp)) }
                )
            }

            state.criteria?.let { criteria -> TextButton(onClick = { editCriteria = true }) {
                Text("${criteria.checkIn} → ${criteria.checkOut} • ${criteria.rooms} phòng • ${criteria.adultsPerRoom} người lớn/phòng • ${criteria.childrenAges.size} trẻ em")
            } }
            Row {
                TextButton(onClick = { showFilters = true }) { Text("Bộ lọc") }
                TextButton(onClick = { sort = (sort + 1) % 4 }) { Text(listOf("Phù hợp", "Gần nhất", "Giá đã tải ↑", "Đánh giá ↓")[sort]) }
                TextButton(onClick = { viewModel.checkVisibleRates(state.hotels.take(20).map { it.id }) }, enabled = state.hotels.isNotEmpty() && !state.isLoadingRates) { Text("Kiểm tra giá 20 chỗ ở đã tải") }
            }
            Text("Bộ lọc/sắp xếp áp dụng cho kết quả đã tải. Giá chưa có không có nghĩa đã hết phòng.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            if (state.isLoadingRates) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.ratesError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
            state.ratesUpdatedAt?.let { Text("Giá cập nhật ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it))} • tổng theo điều kiện đã chọn", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
            if (state.hotels.isNotEmpty()) state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Tất cả", "Hotel", "Hostel", "Guest house").forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BluePrimary, selectedLabelColor = Color.White)
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${hotels.size} chỗ ở", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (mapMode && hotelPins.size > 1) androidx.compose.material3.TextButton(onClick = { compareMap = true }) { Text("So sánh") }
                Text("Nuitee", fontSize = 11.sp, color = GrayText)
                Spacer(Modifier.width(10.dp))
                Text(if (mapMode) "Danh sách" else "Bản đồ", color = BluePrimary, fontSize = 12.sp,
                    modifier = Modifier.clickable { mapMode = !mapMode }.padding(7.dp))
            }

            when {
                state.isSearching && state.hotels.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BluePrimary)
                }
                state.error != null && state.hotels.isEmpty() -> EmptyStaySearch(
                    message = state.error ?: "Không thể tải danh sách.",
                    action = { viewModel.searchForTrip(tripId, radiusKm, forceRefresh = true) },
                    actionLabel = "Thử lại"
                )
                mapMode && hotels.isEmpty() -> EmptyStaySearch(
                    message = "Chưa có chỗ ở để hiển thị trên bản đồ. Hãy mở rộng phạm vi hoặc thay đổi bộ lọc.",
                    action = { selectedType = "Tất cả"; viewModel.searchForTrip(tripId, radiusKm) },
                    actionLabel = "Tìm lại"
                )
                mapMode -> Column(Modifier.weight(1f).fillMaxWidth()) {
                    if (hotels.size > hotelPins.size) Text(
                        "${hotels.size - hotelPins.size} chỗ ở chưa có tọa độ. Bạn vẫn có thể xem trong danh sách.",
                        style = MaterialTheme.typography.bodySmall, color = GrayText, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    com.example.travelmate.ui.components.GoongMap(
                    pins = hotelPins,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onPinClick = { selectedMapId = it }, focusedPinId = selectedMapId,
                    onPointSelected = { draftCenter = it }
                    )
                    Text("Nhấn giữ bản đồ để chọn mốc tìm mới. Kéo/zoom không tự tìm lại.", style = MaterialTheme.typography.bodySmall)
                    draftCenter?.let { point -> TextButton(onClick = { viewModel.chooseCenter(com.example.travelmate.domain.model.Destination(name = "Mốc đã chọn trên bản đồ", latitude = point.latitude, longitude = point.longitude), radiusKm); draftCenter = null; selectedMapId = null }) { Text("Tìm quanh điểm vừa chọn") } }
                    hotels.firstOrNull { it.id == selectedMapId }?.let { hotel -> HotelSearchCard(hotel, hotelDistance(hotel, state.center), state.listRates[hotel.id]) { onPlaceClick(hotel.id) } }
                }
                hotels.isEmpty() -> EmptyStaySearch(
                    message = if (state.hotels.isEmpty()) "Chưa tìm thấy chỗ ở trong khu vực này." else "Không có kết quả cho loại chỗ ở đã chọn.",
                    action = {
                        if (state.hotels.isNotEmpty()) { selectedType = "Tất cả"; minScore = 0.0; minStars = 0.0; maxPrice = null }
                        else {
                            radiusKm = (radiusKm + 2).coerceAtMost(50)
                            viewModel.searchForTrip(tripId, radiusKm)
                        }
                    },
                    actionLabel = if (state.hotels.isNotEmpty()) "Xóa bộ lọc" else "Mở rộng phạm vi"
                )
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(hotels, key = { it.id }) { hotel ->
                        HotelSearchCard(hotel, hotelDistance(hotel, state.center), state.listRates[hotel.id]) { onPlaceClick(hotel.id) }
                    }
                    if (state.hasMore) item { Button(onClick = viewModel::loadMore, enabled = !state.isLoadingMore) { Text(if (state.isLoadingMore) "Đang tải…" else "Tải thêm chỗ ở") } }
                    item {
                        Text("Dữ liệu khách sạn được cung cấp bởi Nuitee", color = GrayText, fontSize = 9.sp,
                            modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun HotelSearchCard(hotel: HotelSummary, distance: Double? = null, quote: com.example.travelmate.domain.model.HotelRateQuote? = null, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFEDF0F7))
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            if (!hotel.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = hotel.imageUrl,
                    contentDescription = hotel.name,
                    modifier = Modifier.size(width = 92.dp, height = 88.dp).clip(RoundedCornerShape(9.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                Surface(Modifier.size(48.dp), color = Color(0xFFE6F0FF), shape = RoundedCornerShape(8.dp)) {
                    Icon(Icons.Default.Hotel, null, tint = BluePrimary, modifier = Modifier.padding(12.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(hotel.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val typeLabel = hotel.type?.takeUnless { it.all(Char::isDigit) } ?: "Chưa phân loại"
                Text(typeLabel, fontSize = 10.sp, color = BluePrimary, modifier = Modifier.padding(top = 4.dp))
                hotel.rating?.let { rating ->
                    Text("${"%.1f".format(Locale.US, rating)}/10${hotel.reviewCount?.let { " ($it đánh giá)" }.orEmpty()}", fontSize = 11.sp, color = Color(0xFFE58A00), modifier = Modifier.padding(top = 3.dp))
                }
                hotel.starRating?.let { Text("Hạng ${it} sao", fontSize = 10.sp) }
                distance?.let { Text("≈ %.1f km đường chim bay từ mốc".format(it / 1000), fontSize = 10.sp) }
                Text(quote?.totalPrice?.let { "Tổng từ %,.0f ${quote.currency.orEmpty()}".format(it) } ?: "Chưa có báo giá", fontSize = 11.sp, color = BluePrimary)
                Text(hotel.address.ifBlank { "Chưa có địa chỉ" }, fontSize = 10.sp, color = GrayText,
                    modifier = Modifier.padding(top = 5.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun hotelDistance(hotel: HotelSummary, center: com.example.travelmate.domain.model.GeoPoint?): Double? {
    if (center == null) return null
    val point = runCatching { com.example.travelmate.domain.model.GeoPoint(hotel.latitude ?: return null, hotel.longitude ?: return null) }.getOrNull() ?: return null
    return com.example.travelmate.domain.model.straightDistance(center, point)
}

@Composable
private fun EmptyStaySearch(message: String, action: () -> Unit, actionLabel: String) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.SearchOff, null, tint = BluePrimary, modifier = Modifier.size(42.dp))
        Text(message, color = GrayText, modifier = Modifier.padding(top = 12.dp))
        Button(onClick = action, modifier = Modifier.padding(top = 16.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) {
            Text(actionLabel)
        }
    }
}
