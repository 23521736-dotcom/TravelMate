package com.example.travelmate.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayBackground
import com.example.travelmate.ui.theme.GrayBorder
import com.example.travelmate.ui.theme.GrayText
import kotlinx.coroutines.launch

private data class StayPlace(
    val name: String,
    val type: String,
    val distance: String,
    val address: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val samplePlaces = listOf(
    StayPlace("Old Quarter Boutique Hotel", "Hotel", "0.4 km", "12 Hàng Bạc St, Hoàn Kiếm", Icons.Default.Hotel),
    StayPlace("Lake View Guest House", "Guest house", "0.6 km", "28 Hàng Bè St, Hoàn Kiếm", Icons.Default.Home),
    StayPlace("Sunrise Hostel Hanoi", "Hostel", "0.8 km", "15 Ngõ Huyện, Hoàn Kiếm", Icons.Default.Luggage),
    StayPlace("Hoan Kiem Apartment", "Apartment", "1.1 km", "5 Tràng Thi, Hoàn Kiếm", Icons.Default.Apartment),
    StayPlace("Central Motel", "Motel", "1.4 km", "42 Lý Thường Kiệt, Hoàn Kiếm", Icons.Default.OtherHouses)
)

@Composable
fun StayOverviewCard(onFindStay: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, GrayBorder.copy(alpha = .45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFFFFF0E2), shape = CircleShape) {
                    Icon(Icons.Default.Bed, null, tint = Color(0xFFF07818), modifier = Modifier.padding(9.dp).size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Chỗ ở", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("Chưa có nơi lưu trú", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("07 Th12 – 10 Th12 • 3 đêm cần đặt", fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onFindStay, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BluePrimary)
            ) { Icon(Icons.Default.Search, null, Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text("Tìm chỗ ở", color = BluePrimary, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun StayTab(onFindPlaceClick: () -> Unit) {
    var showBookedPreview by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(GrayBackground).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showBookedPreview) {
            BookedStayCard(onRemove = { showBookedPreview = false })
        } else {
            Spacer(Modifier.height(20.dp))
            Surface(color = Color(0xFFFFF0E2), shape = CircleShape, modifier = Modifier.size(58.dp)) {
                Icon(Icons.Default.Bed, null, tint = Color(0xFFF07818), modifier = Modifier.padding(15.dp))
            }
            Spacer(Modifier.height(15.dp))
            Text("Chưa có chỗ ở", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Tìm nơi lưu trú và theo dõi số đêm của bạn.", fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(top = 7.dp))
            Spacer(Modifier.height(18.dp))
            Button(onClick = onFindPlaceClick, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) {
                Icon(Icons.Default.Search, null, Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text("Tìm chỗ ở", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { showBookedPreview = true }) { Text("Xem trạng thái đã đặt (demo)") }
        }
    }
}

@Composable
private fun BookedStayCard(onRemove: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Surface(color = Color(0xFFDDF6E4), shape = RoundedCornerShape(7.dp)) { Text("ĐÃ ĐẶT", color = Color(0xFF16853E), fontWeight = FontWeight.Bold, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)) }; Spacer(Modifier.width(8.dp)); Text("Hotel", fontSize = 11.sp, color = BluePrimary) }
            Text("Old Quarter Boutique Hotel", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 11.dp))
            Text("07 Th12 – 10 Th12 • 3 đêm • 2 khách • 1 phòng", fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(top = 5.dp))
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Column { Text("Mã xác nhận", fontSize = 10.sp, color = GrayText); Text("BK-48213", fontWeight = FontWeight.Bold, fontSize = 12.sp) }; Text("1,950,000 đ", color = BluePrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp) }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { Text("Mở bản đồ", fontSize = 11.sp) }; Button(onClick = onRemove, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFE9E9), contentColor = Color(0xFFCA2424))) { Text("Hủy chỗ ở", fontSize = 11.sp) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaySearchScreen(tripId: String, onBackClick: () -> Unit, onPlaceClick: (String) -> Unit) {
    var selectedType by remember { mutableStateOf("Tất cả") }
    var showFilters by remember { mutableStateOf(false) }
    var mapMode by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val places = remember(selectedType) { if (selectedType == "Tất cả") samplePlaces else samplePlaces.filter { it.type == selectedType } }

    Scaffold(
        containerColor = Color(0xFFF7F8FD),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") }
                    Column(Modifier.weight(1f)) {
                        Text("Tìm chỗ ở", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Hà Nội • 07 Th12 – 10 Th12", fontSize = 10.sp, color = GrayText)
                    }
                    IconButton(onClick = { showFilters = true }) { Icon(Icons.Default.Tune, "Bộ lọc", tint = BluePrimary) }
                    Surface(color = BluePrimary, shape = CircleShape, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.Person, null, tint = Color.White, modifier = Modifier.padding(8.dp)) }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchPill(Modifier.weight(1f), Icons.Default.LocationOn, "Gần Chùa Một Cột", true) { }
                SearchPill(Modifier.width(116.dp), null, "Trong 3 km", false) { showFilters = true }
            }
            TypeChips(selectedType) { selectedType = it }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${places.size} địa điểm", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text("Gần nhất⌄", fontSize = 12.sp, color = BluePrimary, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(12.dp))
                Surface(color = if (!mapMode) Color.White else Color.Transparent, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Color(0xFFD9E4F8)), modifier = Modifier.clickable { mapMode = false }) {
                    Text("☷  Danh sách", color = BluePrimary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                }
                Text("  Bản đồ", color = if (mapMode) BluePrimary else GrayText, fontSize = 12.sp, modifier = Modifier.padding(8.dp).clickable { mapMode = true })
            }
            if (mapMode) {
                StayMapPlaceholder(Modifier.weight(1f)) { mapMode = false }
            } else if (places.isEmpty()) {
                EmptyPlaces(Modifier.weight(1f)) { selectedType = "Tất cả" }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(places) { place -> StayPlaceCard(place) { onPlaceClick(place.name.lowercase().replace(" ", "-")) } }
                    item { Text("Powered by Geoapify • © OpenStreetMap contributors", color = GrayText, fontSize = 9.sp, modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                }
            }
        }
    }
    if (showFilters) StayFiltersSheet(
        initialType = selectedType,
        onDismiss = { showFilters = false },
        onApply = { type -> selectedType = type; showFilters = false }
    )
}

@Composable
private fun SearchPill(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String, edit: Boolean, onClick: () -> Unit) {
    Surface(modifier.clickable(onClick = onClick), color = Color.White, shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, Color(0xFFE7EBF5))) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, tint = BluePrimary, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
            if (edit) Icon(Icons.Default.Edit, null, tint = BluePrimary, modifier = Modifier.size(14.dp)) else Icon(Icons.Default.ExpandMore, null, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun TypeChips(selected: String, onSelect: (String) -> Unit) {
    val types = listOf("Tất cả", "Hotel", "Hostel", "Guest house", "Apartment")
    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(types) { type ->
            FilterChip(selected = selected == type, onClick = { onSelect(type) }, label = { Text(type, fontSize = 12.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BluePrimary, selectedLabelColor = Color.White), border = null)
        }
    }
}

@Composable
private fun StayPlaceCard(place: StayPlace, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(12.dp), color = Color.White, border = BorderStroke(1.dp, Color(0xFFEDF0F7))) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Surface(modifier = Modifier.size(48.dp), color = Color(0xFFE6F0FF), shape = RoundedCornerShape(8.dp)) { Icon(place.icon, null, tint = BluePrimary, modifier = Modifier.padding(12.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(place.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 3.dp)) { Surface(color = Color(0xFFDCEAFF), shape = RoundedCornerShape(5.dp)) { Text(place.type, fontSize = 9.sp, color = BluePrimary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)) }; Text("  • ${place.distance}", fontSize = 11.sp, color = BluePrimary) }
                Text(place.address, fontSize = 10.sp, color = GrayText, modifier = Modifier.padding(top = 5.dp))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(17.dp)) { Icon(Icons.Default.Phone, null, tint = BluePrimary, modifier = Modifier.size(15.dp)); Icon(Icons.Default.Language, null, tint = BluePrimary, modifier = Modifier.size(15.dp)) }
            }
            Icon(Icons.Default.BookmarkBorder, null, tint = BluePrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun StayMapPlaceholder(modifier: Modifier, onList: () -> Unit) {
    Box(modifier.fillMaxWidth().background(Color(0xFFDCEFE8)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(color = Color.White, shape = CircleShape) { Icon(Icons.Default.Map, null, tint = BluePrimary, modifier = Modifier.padding(18.dp).size(32.dp)) }
            Text("Chế độ bản đồ", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            Text("Bản đồ chỉ là UI mẫu trong giai đoạn này.", fontSize = 12.sp, color = GrayText)
            TextButton(onClick = onList) { Text("Xem danh sách") }
        }
    }
}

@Composable
private fun EmptyPlaces(modifier: Modifier, onReset: () -> Unit) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(color = Color(0xFFE8F0FF), shape = CircleShape) { Icon(Icons.Default.SearchOff, null, tint = BluePrimary, modifier = Modifier.padding(16.dp).size(28.dp)) }
        Text("Không tìm thấy địa điểm", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        Text("Hãy mở rộng phạm vi hoặc bỏ bớt bộ lọc.", color = GrayText, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Button(onClick = onReset, modifier = Modifier.padding(top = 18.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) { Text("Đặt lại bộ lọc") }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StayFiltersSheet(initialType: String, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var type by remember { mutableStateOf(initialType) }
    var radius by remember { mutableFloatStateOf(3f) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Bộ lọc", fontSize = 20.sp, fontWeight = FontWeight.Bold); TextButton(onClick = { type = "Tất cả"; radius = 3f }) { Text("Đặt lại") } }
            Text("Loại chỗ ở", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Hotel", "Hostel", "Guest house", "Apartment", "Motel").forEach { item -> FilterChip(selected = type == item, onClick = { type = item }, label = { Text(item, fontSize = 12.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BluePrimary, selectedLabelColor = Color.White)) } }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text("Phạm vi tìm kiếm", fontWeight = FontWeight.Bold, fontSize = 13.sp); Text("${radius.toInt()} km", color = BluePrimary, fontSize = 13.sp) }
            Slider(value = radius, onValueChange = { radius = it }, valueRange = 1f..10f, colors = SliderDefaults.colors(thumbColor = BluePrimary, activeTrackColor = BluePrimary))
            Text("Sắp xếp theo", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
            listOf("Gần nhất", "Tên A–Z").forEach { label -> Row(Modifier.fillMaxWidth().clickable { }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = label == "Gần nhất", onClick = null, colors = RadioButtonDefaults.colors(selectedColor = BluePrimary)); Text(label, modifier = Modifier.padding(start = 8.dp), fontSize = 14.sp) } }
            Button(onClick = { onApply(type) }, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp).height(48.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) { Text("Hiển thị kết quả", fontWeight = FontWeight.Bold) }
        }
    }
}
