package com.example.travelmate.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.travelmate.domain.model.Stay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.ui.screen.components.showDatePicker
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SavedStayDialog(stay: Stay, trip: Trip?, others: List<Stay>, canEdit: Boolean, busy: Boolean, error: String?, onDismiss: () -> Unit, onSave: (Stay) -> Unit) {
    val context = LocalContext.current
    val format = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false } }
    var start by rememberSaveable(stay.id) { mutableStateOf(format.format(Date(stay.checkInAt))) }
    var end by rememberSaveable(stay.id) { mutableStateOf(format.format(Date(stay.checkOutAt))) }
    var guests by rememberSaveable(stay.id) { mutableStateOf(stay.guests.toString()) }
    var rooms by rememberSaveable(stay.id) { mutableStateOf(stay.rooms.toString()) }
    var notes by rememberSaveable(stay.id) { mutableStateOf(stay.notes.orEmpty()) }
    var validation by remember { mutableStateOf<String?>(null) }
    var warning by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Stay?>(null) }
    if (warning != null) StayAlertDialog(StayAlert.OUTSIDE_TRIP, onDismiss = { warning = null; pending = null },
        onConfirm = { warning = null; pending?.let(onSave) }, message = warning)
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(stay.placeName) }, text = {
        Column(Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Lựa chọn đã lưu • chưa phải xác nhận đặt phòng")
            Text(stay.address.ifBlank { "Chưa có địa chỉ từ nhà cung cấp." })
            OutlinedButton(enabled = canEdit && !busy, onClick = { showDatePicker(context, null) { start = it } }, modifier = Modifier.fillMaxWidth()) { Text("Nhận phòng: $start") }
            OutlinedButton(enabled = canEdit && !busy, onClick = { showDatePicker(context, null) { end = it } }, modifier = Modifier.fillMaxWidth()) { Text("Trả phòng: $end") }
            OutlinedTextField(guests, { guests = it }, readOnly = !canEdit, label = { Text("Số khách") }, singleLine = true)
            OutlinedTextField(rooms, { rooms = it }, readOnly = !canEdit, label = { Text("Số phòng") }, singleLine = true)
            OutlinedTextField(notes, { notes = it.take(1000) }, readOnly = !canEdit, label = { Text("Ghi chú") }, minLines = 3)
            (validation ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }, confirmButton = { if (canEdit) TextButton(enabled = !busy, onClick = {
        val first = runCatching { format.parse(start)?.time }.getOrNull()
        val last = runCatching { format.parse(end)?.time }.getOrNull()
        val g = guests.toIntOrNull(); val r = rooms.toIntOrNull()
        if (first == null || last == null || last <= first || g == null || g !in 1..32 || r == null || r !in 1..8 || stay.childrenAges.size >= g) {
            validation = "Kiểm tra ngày nhận/trả phòng, số khách (1–32), số phòng (1–8), và người lớn đi cùng trẻ em."; return@TextButton
        }
        val changed = stay.copy(checkInAt = first, checkOutAt = last, guests = g, rooms = r, notes = notes.trim())
        val outside = trip != null && (first < trip.startDate || last > trip.endDate)
        val overlap = others.any { it.id != stay.id && first < it.checkOutAt && last > it.checkInAt }
        if (outside || overlap) {
            pending = changed
            warning = listOfNotNull(if (outside) "Ngày lưu trú nằm ngoài thời gian chuyến đi." else null,
                if (overlap) "Lựa chọn này trùng ngày với một chỗ ở đã lưu. Shortlist không xác nhận có phòng." else null).joinToString("\n")
        } else onSave(changed)
    }) { Text("Lưu thay đổi") } }, dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Đóng") } })
}
