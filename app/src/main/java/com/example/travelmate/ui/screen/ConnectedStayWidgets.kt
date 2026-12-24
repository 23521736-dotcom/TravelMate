package com.example.travelmate.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.travelmate.domain.model.Stay
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayBackground
import com.example.travelmate.ui.theme.GrayBorder
import com.example.travelmate.ui.theme.GrayText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StayOverviewCard(onFindStay: () -> Unit, stay: Stay?) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, GrayBorder.copy(alpha = .45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFFFFF0E2), shape = CircleShape) {
                    Icon(Icons.Default.Bed, null, tint = Color(0xFFF07818), modifier = Modifier.padding(9.dp))
                }
                Text("Chỗ ở", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(start = 12.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(stay?.placeName ?: "Chưa có nơi lưu trú", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                stay?.let { "${dateLabel(it.checkInAt)} – ${dateLabel(it.checkOutAt)} • ${it.guests} khách" }
                    ?: "Lưu khách sạn vào chuyến đi để theo dõi tại đây.",
                fontSize = 12.sp,
                color = GrayText,
                modifier = Modifier.padding(top = 4.dp)
            )
            OutlinedButton(
                onClick = onFindStay,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BluePrimary)
            ) {
                Icon(Icons.Default.Search, null)
                Text(if (stay == null) "Tìm chỗ ở" else "Tìm thêm chỗ ở", color = BluePrimary, modifier = Modifier.padding(start = 7.dp))
            }
        }
    }
}

@Composable
fun StayTab(
    stays: List<Stay>,
    isLoading: Boolean,
    error: String?,
    onFindPlaceClick: () -> Unit,
    onRefresh: () -> Unit,
    onRemoveStay: (Stay) -> Unit,
    onOpenStay: (Stay) -> Unit = {},
    canEdit: Boolean = true
) {
    Column(Modifier.fillMaxSize().background(GrayBackground).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Chỗ ở", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp)); Text("Tải lại") }
            TextButton(onClick = onFindPlaceClick) { Text("+ Tìm") }
        }
        when {
            isLoading && stays.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp), color = BluePrimary)
            stays.isEmpty() -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Surface(color = Color(0xFFFFF0E2), shape = CircleShape) {
                    Icon(Icons.Default.Bed, null, tint = Color(0xFFF07818), modifier = Modifier.padding(15.dp))
                }
                Text("Chưa có chỗ ở", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Text("Tìm và lưu khách sạn để theo dõi cùng chuyến đi.", fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 6.dp))
                Button(onClick = onFindPlaceClick, modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) {
                    Icon(Icons.Default.Search, null)
                    Text("Tìm chỗ ở", modifier = Modifier.padding(start = 8.dp))
                }
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
            ) {
                items(stays, key = { it.id }) { stay ->
                    StayListCard(stay, onRemove = { onRemoveStay(stay) }, onOpen = { onOpenStay(stay) }, canEdit = canEdit)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun StayListCard(stay: Stay, onRemove: () -> Unit, onOpen: () -> Unit, canEdit: Boolean) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFFE6F0FF), shape = RoundedCornerShape(8.dp)) {
                    Icon(Icons.Default.Hotel, null, tint = BluePrimary, modifier = Modifier.padding(10.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(stay.placeName, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (stay.status == Stay.STATUS_BOOKED) "Bạn đánh dấu đã đặt" else "Đang cân nhắc", color = BluePrimary, fontSize = 10.sp)
                }
                if (canEdit && stay.status != Stay.STATUS_BOOKED) {
                    androidx.compose.material3.IconButton(onClick = onRemove) {
                        Icon(Icons.Default.Delete, "Xóa shortlist", tint = GrayText)
                    }
                }
            }
            Text(stay.address.ifBlank { "Chưa có địa chỉ" }, fontSize = 11.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp))
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
            Text("${dateLabel(stay.checkInAt)} – ${dateLabel(stay.checkOutAt)} • ${stay.guests} khách • ${stay.rooms} phòng", fontSize = 11.sp, color = GrayText)
            if (stay.status != Stay.STATUS_BOOKED) {
                Text("Chưa đặt phòng", fontSize = 10.sp, color = GrayText, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

private fun dateLabel(timestamp: Long): String =
    if (timestamp <= 0L) "Chưa có ngày" else SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(Date(timestamp))
