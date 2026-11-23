package com.example.travelmate.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayBackground
import com.example.travelmate.ui.theme.GrayText

private const val HOTEL_IMAGE = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=1000"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StayDetailScreen(tripId: String, onBackClick: () -> Unit, onReserveClick: () -> Unit) {
    Scaffold(
        containerColor = GrayBackground,
        bottomBar = {
            Surface(shadowElevation = 10.dp, color = Color.White) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Từ mỗi đêm", fontSize = 10.sp, color = GrayText); Text("$185", fontWeight = FontWeight.Bold, fontSize = 20.sp); Text("giá chỉ mang tính tham khảo", fontSize = 9.sp, color = GrayText) }
                    Button(onClick = onReserveClick, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary), modifier = Modifier.height(46.dp)) { Text("Đặt chỗ", fontWeight = FontWeight.Bold) }
                }
            }
        },
        topBar = { CenterAlignedTopAppBar(title = { Text("Chi tiết chỗ ở", fontSize = 16.sp, fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } }, actions = { IconButton(onClick = {}) { Icon(Icons.Default.BookmarkBorder, "Lưu") }; IconButton(onClick = {}) { Icon(Icons.Default.MoreVert, "Khác") } }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(205.dp)) {
                AsyncImage(HOTEL_IMAGE, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Surface(color = Color.White.copy(.92f), shape = CircleShape, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) { Icon(Icons.Default.BookmarkBorder, null, tint = BluePrimary, modifier = Modifier.padding(10.dp)) }
            }
            Column(Modifier.padding(16.dp)) {
                Text("Old Quarter Boutique Hotel", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { TypeBadge("HOTEL"); Text("  •  0.4 km từ Chùa Một Cột", fontSize = 11.sp, color = BluePrimary) }
                Text("★ 4.8 (124)", fontSize = 12.sp, color = Color(0xFFFF9800), modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(15.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.weight(1f)) { ContactAction(Icons.Default.Phone, "Gọi") }; Box(Modifier.weight(1f)) { ContactAction(Icons.Default.Language, "Website") }; Box(Modifier.weight(1f)) { ContactAction(Icons.Default.Directions, "Chỉ đường") } }
                Spacer(Modifier.height(18.dp))
                Text("TỔNG QUAN & LIÊN HỆ", fontSize = 11.sp, color = GrayText, fontWeight = FontWeight.Bold)
                DetailContact(Icons.Default.LocationOn, "Địa chỉ", "12 Hàng Bạc St, Hoàn Kiếm, Hà Nội")
                DetailContact(Icons.Default.Phone, "Điện thoại", "+84 24 3828 0000")
                DetailContact(Icons.Default.Language, "Website", "oldquarterboutique.example.com")
                DetailContact(Icons.Default.Schedule, "Giờ mở cửa", "Mở cửa 24 giờ  •")
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Tiện nghi nổi bật", fontWeight = FontWeight.Bold, fontSize = 16.sp); Text("6 tiện nghi", color = BluePrimary, fontSize = 11.sp) }
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("✈ Wi‑Fi miễn phí", "♿ Lối đi xe lăn", "❄ Điều hòa", "☕ Có bữa sáng").forEach { Amenity(it) } }
                Spacer(Modifier.height(18.dp))
                Text("Không gian", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { AsyncImage(HOTEL_IMAGE, null, Modifier.weight(1f).height(100.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop); AsyncImage("https://images.unsplash.com/photo-1445019980597-93fa8acb246c?w=500", null, Modifier.weight(1f).height(100.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
                Surface(color = Color(0xFFEAF3FF), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) { Row(Modifier.padding(12.dp)) { Icon(Icons.Default.Info, null, tint = BluePrimary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Giá và tình trạng phòng không hiển thị ở đây. Liên hệ nơi lưu trú hoặc đặt trên đối tác.", fontSize = 11.sp, color = GrayText) } }
            }
        }
    }
}

@Composable private fun TypeBadge(text: String) { Surface(color = Color(0xFFDCEAFF), shape = RoundedCornerShape(5.dp)) { Text(text, color = BluePrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) } }
@Composable private fun ContactAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) { Surface(color = Color.White, shape = RoundedCornerShape(9.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, tint = BluePrimary, modifier = Modifier.size(18.dp)); Text(label, fontSize = 10.sp, color = BluePrimary, modifier = Modifier.padding(top = 4.dp)) } } }
@Composable private fun DetailContact(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) { Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { Surface(color = Color(0xFFEAF3FF), shape = CircleShape) { Icon(icon, null, tint = BluePrimary, modifier = Modifier.padding(7.dp).size(15.dp)) }; Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(label.uppercase(), fontSize = 9.sp, color = GrayText); Text(value, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Icon(Icons.Default.ChevronRight, null, tint = GrayText, modifier = Modifier.size(17.dp)) } }
@Composable private fun Amenity(label: String) { Surface(color = Color(0xFFF1F6FE), shape = RoundedCornerShape(8.dp)) { Text(label, color = BluePrimary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) } }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SaveStayScreen(onBackClick: () -> Unit, onSave: () -> Unit) {
    var status by remember { mutableStateOf("Đã đặt") }
    var nights by remember { mutableIntStateOf(3) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var alert by remember { mutableStateOf<StayAlert?>(null) }
    Scaffold(containerColor = GrayBackground, snackbarHost = { SnackbarHost(snackbar) }, topBar = { TopAppBar(title = { Text("Lưu chỗ ở", fontSize = 17.sp, fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.Default.Close, "Đóng") } }, actions = { Surface(color = BluePrimary, shape = CircleShape, modifier = Modifier.padding(end = 12.dp).size(32.dp)) { Icon(Icons.Default.Person, null, tint = Color.White, modifier = Modifier.padding(8.dp)) } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            Surface(color = Color.White, shape = RoundedCornerShape(10.dp)) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Surface(color = Color(0xFFE6F0FF), shape = RoundedCornerShape(7.dp)) { Icon(Icons.Default.Hotel, null, tint = BluePrimary, modifier = Modifier.padding(9.dp)) }; Spacer(Modifier.width(10.dp)); Column { Text("Old Quarter Boutique Hotel", fontWeight = FontWeight.Bold, fontSize = 13.sp); Text("12 Hàng Bạc St, Hoàn Kiếm", fontSize = 10.sp, color = GrayText) } } }
            FormTitle("NGÀY")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { DateBox("Nhận phòng", "07 Th12, 2026", Modifier.weight(1f)); DateBox("Trả phòng", "10 Th12, 2026", Modifier.weight(1f)) }
            Text("Thời gian: 07 Th12 – 10 Th12", fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp)); TypeBadge("$nights đêm")
            FormTitle("KHÁCH")
            CounterRow(Icons.Default.Group, "Khách")
            CounterRow(Icons.Default.MeetingRoom, "Phòng", 1)
            FormTitle("GIÁ")
            Surface(color = Color.White, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text("Giá mỗi đêm", fontSize = 10.sp, color = GrayText); Text("650,000 đ", fontWeight = FontWeight.Bold); HorizontalDivider(Modifier.padding(vertical = 10.dp)); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Tổng", fontWeight = FontWeight.Bold); Text("1,950,000 đ", fontWeight = FontWeight.ExtraBold, color = BluePrimary) } } }
            Surface(color = Color(0xFFE5F2FF), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Row(Modifier.padding(10.dp)) { Icon(Icons.Default.Info, null, tint = BluePrimary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Thêm 1,950,000 đ vào chi phí Lưu trú. Ngân sách còn lại: 18,050,000 đ.", fontSize = 10.sp, color = BluePrimary) } }
            FormTitle("TRẠNG THÁI")
            Row(Modifier.fillMaxWidth()) { listOf("Shortlist", "Đã đặt").forEach { option -> FilterChip(selected = status == option, onClick = { status = option }, label = { Text(option, fontSize = 12.sp) }, modifier = Modifier.weight(1f).padding(horizontal = 3.dp), colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BluePrimary, selectedLabelColor = Color.White)) } }
            OutlinedTextField("BK-48213", onValueChange = {}, label = { Text("Mã xác nhận (không bắt buộc)") }, trailingIcon = { Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp)) }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            OutlinedTextField("", onValueChange = {}, label = { Text("Ghi chú (không bắt buộc)") }, placeholder = { Text("Yêu cầu đặc biệt, hướng dẫn nhận phòng...", fontSize = 11.sp) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(90.dp))
            ToggleLine("Thêm check-in/check-out vào lịch trình", true); ToggleLine("Thêm chi phí vào Chi tiêu", true)
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedButton(onClick = { alert = StayAlert.OUTSIDE_TRIP }, modifier = Modifier.weight(1f)) { Text("Kiểm tra ngày") }; Button(onClick = { alert = StayAlert.OVER_BUDGET }, modifier = Modifier.weight(2f), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) { Text("Lưu", fontWeight = FontWeight.Bold) } }
        }
    }
    alert?.let { active -> StayAlertDialog(active, onDismiss = { alert = null }, onConfirm = { alert = null; onSave() }) }
}
@Composable private fun FormTitle(text: String) { Text(text, color = GrayText, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) }
@Composable private fun DateBox(label: String, value: String, modifier: Modifier) { Surface(modifier, color = Color.White, shape = RoundedCornerShape(10.dp)) { Column(Modifier.padding(11.dp)) { Text(label, fontSize = 10.sp, color = GrayText); Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp)); Icon(Icons.Default.CalendarMonth, null, tint = BluePrimary, modifier = Modifier.align(Alignment.End).size(15.dp)) } } }
@Composable private fun CounterRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, initial: Int = 2) { var count by remember { mutableIntStateOf(initial) }; Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = BluePrimary, modifier = Modifier.size(18.dp)); Text(label, modifier = Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.sp); IconButton(onClick = { if (count > 1) count-- }) { Icon(Icons.Default.RemoveCircleOutline, null, tint = BluePrimary) }; Text("$count", fontWeight = FontWeight.Bold); IconButton(onClick = { count++ }) { Icon(Icons.Default.AddCircle, null, tint = BluePrimary) } } }
@Composable private fun ToggleLine(label: String, enabled: Boolean) { var checked by remember { mutableStateOf(enabled) }; Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f)); Switch(checked, { checked = it }, colors = SwitchDefaults.colors(checkedTrackColor = BluePrimary)) } }
