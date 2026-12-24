package com.example.travelmate.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.viewmodel.ActivityPlaceViewModel

@Composable
fun ActivityPlacePicker(viewModel: ActivityPlaceViewModel, activityType: String, onDismiss: () -> Unit, onConfirm: (Destination?) -> Unit) {
    val state by viewModel.uiState.collectAsState()
    var region by remember { mutableStateOf("") }
    var nearest by remember { mutableStateOf(false) }
    var showSelectedMap by remember { mutableStateOf(false) }
    val keywords = when (activityType) {
        "Ăn uống", "Food" -> listOf("Nhà hàng", "Quán ăn", "Cà phê")
        "Mua sắm", "Shopping" -> listOf("Chợ", "Siêu thị", "Trung tâm thương mại")
        "Di chuyển", "Transport" -> listOf("Nhà ga", "Bến xe", "Sân bay")
        "Lưu trú", "Stay" -> listOf("Khách sạn", "Nhà nghỉ", "Homestay")
        else -> listOf("Chùa", "Bảo tàng", "Công viên")
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.9f), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp).imePadding().verticalScroll(rememberScrollState())) {
                Text("Chọn địa điểm hoạt động", style = MaterialTheme.typography.titleLarge)
                Text("Tìm trong: ${state.area?.province ?: "Chưa xác định"}")
                OutlinedTextField(region, { region = it }, label = { Text("Đổi khu vực (tỉnh/thành hoặc địa điểm)") }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { viewModel.changeArea(region) }, enabled = !state.busy && region.trim().length >= 3) { Text("Dùng khu vực này") }
                Text("Khoảng cách từ: ${state.originLabel.ifBlank { "Chưa có mốc" }}", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(state.query, viewModel::search, label = { Text("Tên địa điểm") }, modifier = Modifier.fillMaxWidth(), enabled = state.area != null)
                androidx.compose.foundation.lazy.LazyRow {
                    items(keywords.size) { index -> val keyword = keywords[index]; TextButton(onClick = { viewModel.search(keyword) }, enabled = state.area != null && !state.busy) { Text(keyword) } }
                }
                FilterChip(selected = nearest, onClick = { nearest = !nearest }, label = { Text(if (nearest) "Gần nhất" else "Phù hợp nhất") })
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!state.busy && state.query.trim().length >= 3 && state.results.isEmpty() && state.error == null) Text("Không có kết quả trong khu vực này. Đổi từ khóa hoặc khu vực.")
                val results = if (nearest) state.results.sortedBy { it.distanceMeters ?: Double.MAX_VALUE } else state.results
                results.forEach { item ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(enabled = !state.busy) { viewModel.select(item) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text(item.address)
                            Text(item.distanceMeters?.let { "Khoảng %.1f km từ mốc (tham khảo)".format(it / 1000) } ?: "Chưa có khoảng cách", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                state.selected?.let { place ->
                    Text("Đã chọn: ${place.name}", style = MaterialTheme.typography.titleSmall)
                    Text(place.location)
                    TextButton(onClick = { showSelectedMap = !showSelectedMap }) { Text("Xem trên bản đồ") }
                    if (showSelectedMap) GoongMap(listOf(MapPin(place.id, place.name, GeoPoint(place.latitude, place.longitude))), Modifier.fillMaxWidth().height(220.dp))
                    TextButton(onClick = viewModel::clearSelection) { Text("Bỏ vị trí trên bản đồ") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Hủy") }
                    Button(onClick = { onConfirm(state.selected) }, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("Xong") }
                }
            }
        }
    }
}
