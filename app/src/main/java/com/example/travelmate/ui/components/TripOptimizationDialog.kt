package com.example.travelmate.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.domain.model.GeoPoint
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripOptimizationPolicy
import com.example.travelmate.ui.viewmodel.TripOptimizationViewModel

@Composable
fun TripOptimizationDialog(trip: Trip, dayIndex: Int, onDismiss: () -> Unit, onSaved: () -> Unit = {}, viewModel: TripOptimizationViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val availability = MapFeatureAvailability.current()
    val activities = trip.itinerary.getOrNull(dayIndex)?.activities.orEmpty()
    LaunchedEffect(trip.id, dayIndex) { viewModel.open(trip, dayIndex) }
    LaunchedEffect(state.saved) { if (state.saved) { onSaved(); onDismiss() } }
    DisposableEffect(Unit) { onDispose { viewModel.close() } }
    AlertDialog(
        onDismissRequest = { if (!state.saving) onDismiss() },
        title = { Text("Tối ưu lịch trình ngày ${dayIndex + 1}") },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                if (!availability.routingReady || !availability.mapReady) MapFeatureNotice(availability)
                if (availability.routingReady && !availability.mapReady) Text("Cần hiển thị được bản đồ để xác nhận vị trí trước khi tối ưu.", style = MaterialTheme.typography.bodySmall)
                if (!TripOptimizationPolicy.supports(activities.size)) FeatureNotice("Chưa đủ điều kiện tối ưu", "Ngày này có ${activities.size} hoạt động. Chọn ngày có từ 3 đến 10 điểm để tối ưu; bạn vẫn có thể tự sắp xếp lịch trình.")
                Text("Có ${activities.size} hoạt động. Hoạt động có giờ cố định sẽ được giữ nguyên vị trí.")
                Text("Cần tra cứu ${activities.count { it.latitude == null || it.longitude == null }} địa chỉ chưa có vị trí. Hãy kiểm tra các vị trí trên bản đồ trước khi tính lộ trình.")
                TextButton(onClick = { viewModel.resolveAddresses() }, enabled = availability.routingReady && availability.mapReady && !state.busy && TripOptimizationPolicy.supports(activities.size)) { Text("Xác định vị trí các hoạt động") }
                if (state.resolved.isNotEmpty()) {
                    GoongMap(state.resolved.mapIndexed { index, activity -> MapPin(activity.id, "${index + 1}. ${activity.title}", GeoPoint(activity.latitude!!, activity.longitude!!)) }, Modifier.fillMaxWidth().height(220.dp))
                    state.resolved.forEachIndexed { index, activity -> Text("${index + 1}. ${activity.title}: ${activity.latitude}, ${activity.longitude}") }
                    TextButton(onClick = { viewModel.optimize() }, enabled = availability.routingReady && !state.busy) { Text("Xác nhận vị trí và tính phương án") }
                }
                if (state.preview.isNotEmpty()) {
                    Text("Thứ tự đề xuất:")
                    state.preview.forEachIndexed { index, activity -> Text("${index + 1}. ${activity.title} ${activity.time}") }
                    state.estimate?.let { Text("%.1f km • %.0f phút di chuyển".format(it.meters / 1000, it.seconds / 60)) }
                }
                if (state.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.loadingLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.save() }, enabled = !state.busy && state.preview.isNotEmpty()) { Text("Áp dụng vào lịch trình") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.saving) { Text(if (state.busy) "Dừng và đóng" else "Đóng") } }
    )
}
