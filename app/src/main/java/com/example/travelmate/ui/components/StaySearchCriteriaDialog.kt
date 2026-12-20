package com.example.travelmate.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.travelmate.domain.model.StaySearchCriteria

@Composable
fun StaySearchCriteriaDialog(initial: StaySearchCriteria, onDismiss: () -> Unit, onApply: (StaySearchCriteria) -> Unit) {
    var start by remember { mutableStateOf(initial.checkIn) }
    var end by remember { mutableStateOf(initial.checkOut) }
    var rooms by remember { mutableStateOf(initial.rooms.toString()) }
    var adults by remember { mutableStateOf(initial.adultsPerRoom.toString()) }
    var ages by remember { mutableStateOf(initial.childrenAges.joinToString(",")) }
    var currency by remember { mutableStateOf(initial.currency) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ngày, phòng và khách") }, text = {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(start, { start = it }, label = { Text("Nhận phòng (yyyy-MM-dd)") }, singleLine = true)
            OutlinedTextField(end, { end = it }, label = { Text("Trả phòng (yyyy-MM-dd)") }, singleLine = true)
            OutlinedTextField(rooms, { rooms = it }, label = { Text("Số phòng (1–8)") }, singleLine = true)
            OutlinedTextField(adults, { adults = it }, label = { Text("Người lớn mỗi phòng (1–8)") }, singleLine = true)
            OutlinedTextField(ages, { ages = it }, label = { Text("Tuổi trẻ em, cách nhau dấu phẩy") })
            OutlinedTextField(currency, { currency = it.uppercase(java.util.Locale.ROOT) }, label = { Text("Tiền tệ: VND, USD…") }, singleLine = true)
            Text("Có trẻ em: hiện hỗ trợ một phòng để phân bổ khách chính xác. Điều kiện tìm kiếm không đổi ngày chuyến đi.", style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = {
        try {
            val value = initial.copy(checkIn = start.trim(), checkOut = end.trim(), rooms = rooms.toInt(), adultsPerRoom = adults.toInt(), childrenAges = if (ages.isBlank()) emptyList() else ages.split(',').map { it.trim().toInt() }, currency = currency.trim())
            value.rateSearch(listOf("validation"))
            onApply(value)
        } catch (e: Exception) { error = if (e is NumberFormatException) "Nhập số phòng, người lớn và tuổi hợp lệ." else e.message ?: "Thông tin không hợp lệ." }
    }) { Text("Áp dụng") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } })
}
