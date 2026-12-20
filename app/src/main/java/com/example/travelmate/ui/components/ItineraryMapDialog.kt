package com.example.travelmate.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.viewmodel.ItineraryMapViewModel

private val dayColors = listOf(0xFF1565C0.toInt(), 0xFFD84315.toInt(), 0xFF6A1B9A.toInt(), 0xFF008577.toInt())

@Composable
fun ItineraryMapDialog(trip: Trip, initialDay: Int, onDismiss: () -> Unit, viewModel: ItineraryMapViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    var selectedId by remember { mutableStateOf<String?>(null) }
    var showLegend by remember { mutableStateOf(true) }
    var fit by remember { mutableIntStateOf(0) }
    LaunchedEffect(trip.itinerary) { viewModel.open(trip, initialDay); selectedId = null }
    DisposableEffect(Unit) { onDispose { viewModel.stop() } }
    val rows = remember(trip.itinerary, state.day) {
        trip.itinerary.flatMapIndexed { day, value -> if (state.day < 0 || state.day == day)
            value.activities.mapIndexed { index, activity -> Triple(day, index, activity) } else emptyList() }
    }
    val pins = remember(rows) { rows.mapNotNull { (day, index, activity) -> activity.mapPoint()?.let {
        MapPin(activity.id, "Ngày ${day + 1} • ${index + 1}. ${activity.title}", it, "${day + 1}.${index + 1}", dayColors[day % dayColors.size])
    } } }
    val lines = remember(state.legs) { state.legs.mapNotNull { it.route?.let { route -> MapLine(decodeRoute(route.encodedPolyline)) } } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().systemBarsPadding(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(12.dp)) {
                Row { Text("Bản đồ lịch trình", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f)); TextButton(onClick = onDismiss) { Text("Đóng") } }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(state.day == -1, { selectedId = null; viewModel.chooseDay(-1) }, label = { Text("Toàn chuyến") }) }
                    items(trip.itinerary.size) { day -> FilterChip(state.day == day, { selectedId = null; viewModel.chooseDay(day) }, label = { Text("Ngày ${day + 1}") }) }
                }
                GoongMap(pins, Modifier.fillMaxWidth().weight(1f), onPinClick = { selectedId = it }, lines = lines, focusedPinId = selectedId, fitKey = fit)
                Row { TextButton(onClick = { selectedId = null; fit++ }) { Text("Hiện toàn bộ") }; TextButton(onClick = { showLegend = !showLegend }) { Text("Chú giải") } }
                if (showLegend) Text("Số N.M = ngày N, hoạt động M. Màu phân biệt ngày. Đường liền xanh = tuyến ô tô đã tính; chưa tính thì chỉ hiện điểm. Điểm trùng vị trí dùng chung cụm số; chọn thẻ bên dưới để xem từng hoạt động.", style = MaterialTheme.typography.bodySmall)
                val missing = rows.count { it.third.mapPoint() == null }
                if (missing > 0) Text("$missing hoạt động chưa có vị trí. Mở chỉnh sửa hoạt động để bổ sung.", color = MaterialTheme.colorScheme.error)
                if (state.day >= 0) Row {
                    TextButton(onClick = viewModel::calculate, enabled = !state.busy) { Text("Tính đường đi ngày này") }
                    if (state.busy) TextButton(onClick = viewModel::stop) { Text("Dừng") }
                } else Text("Chọn một ngày để tính tuyến. Không tự nối chặng giữa các ngày.", style = MaterialTheme.typography.bodySmall)
                if (state.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(state.progress) }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.legs.isNotEmpty()) {
                    val good = state.legs.mapNotNull { it.route?.estimate }
                    Text("Các chặng tính được: %.1f km • %.0f phút (không gồm thời gian dừng)".format(good.sumOf { it.meters } / 1000, good.sumOf { it.seconds } / 60))
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 230.dp)) {
                    items(rows, key = { "${it.first}:${it.second}:${it.third.id}" }) { (day, index, activity) ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { selectedId = activity.id }) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${day + 1}.${index + 1} • ${activity.time} • ${activity.title}", style = MaterialTheme.typography.titleSmall)
                                Text(activity.location.ifBlank { "Chưa có địa điểm" })
                                if (activity.note.isNotBlank()) Text(activity.note)
                                if (selectedId == activity.id) Text("Đang chọn • ${activity.type}")
                                state.legs.filter { it.fromId == activity.id }.forEach { leg ->
                                    val next = rows.firstOrNull { it.third.id == leg.toId }?.third?.title.orEmpty()
                                    Text(leg.route?.let { "→ $next: %.1f km • %.0f phút".format(it.estimate.meters / 1000, it.estimate.seconds / 60) }
                                        ?: "→ $next: ${leg.error}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
