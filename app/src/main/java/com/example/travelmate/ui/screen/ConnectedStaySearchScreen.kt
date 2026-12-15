package com.example.travelmate.ui.screen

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
    var selectedType by remember { mutableStateOf("Tất cả") }
    var radiusKm by remember { mutableStateOf(3) }
    var mapMode by remember { mutableStateOf(false) }
    var compareMap by remember { mutableStateOf(false) }

    LaunchedEffect(tripId) { viewModel.searchForTrip(tripId, radiusKm) }

    val hotels = remember(state.hotels, selectedType) {
        if (selectedType == "Tất cả") state.hotels
        else state.hotels.filter { hotel ->
            val type = hotel.type.orEmpty()
            if (selectedType == "Hotel") type.isBlank() || type.all(Char::isDigit) || type.contains("hotel", ignoreCase = true)
            else type.contains(selectedType, ignoreCase = true)
        }
    }
    val hotelPins = remember(hotels) { hotels.mapNotNull { hotel ->
        val lat = hotel.latitude ?: return@mapNotNull null
        val lng = hotel.longitude ?: return@mapNotNull null
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0 || (lat == 0.0 && lng == 0.0)) return@mapNotNull null
        com.example.travelmate.ui.components.MapPin(hotel.id, hotel.name, com.example.travelmate.domain.model.GeoPoint(lat, lng))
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
                IconButton(onClick = { viewModel.searchForTrip(tripId, radiusKm) }) {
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
                    modifier = Modifier.weight(1f),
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
                    action = { viewModel.searchForTrip(tripId, radiusKm) },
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
                    onPinClick = onPlaceClick
                    )
                }
                hotels.isEmpty() -> EmptyStaySearch(
                    message = if (state.hotels.isEmpty()) "Chưa tìm thấy chỗ ở trong khu vực này." else "Không có kết quả cho loại chỗ ở đã chọn.",
                    action = {
                        if (state.hotels.isNotEmpty()) selectedType = "Tất cả"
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
                        HotelSearchCard(hotel) { onPlaceClick(hotel.id) }
                    }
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
private fun HotelSearchCard(hotel: HotelSummary, onClick: () -> Unit) {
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
                val typeLabel = hotel.type?.takeUnless { it.all(Char::isDigit) } ?: "Hotel"
                Text(typeLabel, fontSize = 10.sp, color = BluePrimary, modifier = Modifier.padding(top = 4.dp))
                hotel.rating?.let { rating ->
                    Text("★ ${"%.1f".format(Locale.US, rating)}${hotel.reviewCount?.let { " ($it đánh giá)" }.orEmpty()}", fontSize = 11.sp, color = Color(0xFFE58A00), modifier = Modifier.padding(top = 3.dp))
                }
                Text(hotel.address.ifBlank { "Chưa có địa chỉ" }, fontSize = 10.sp, color = GrayText,
                    modifier = Modifier.padding(top = 5.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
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
