package com.example.travelmate.ui.components
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*

@Composable
fun StayFilterDialog(initialScore: Double, initialStars: Double, initialPrice: Double?, currency: String, onDismiss: () -> Unit, onApply: (Double, Double, Double?) -> Unit) {
    var score by remember { mutableStateOf(initialScore.toString()) }
    var stars by remember { mutableStateOf(initialStars.toString()) }
    var price by remember { mutableStateOf(initialPrice?.toString().orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Lọc kết quả đã tải") }, text = {
        Column {
            OutlinedTextField(score, { score = it }, label = { Text("Điểm đánh giá tối thiểu (0–10)") })
            OutlinedTextField(stars, { stars = it }, label = { Text("Hạng sao tối thiểu (0–5)") })
            OutlinedTextField(price, { price = it }, label = { Text("Tổng giá tối đa ($currency), bỏ trống để bỏ lọc") })
            Text("Lọc giá chỉ dùng chỗ ở có báo giá cùng điều kiện tìm kiếm. Dữ liệu thiếu không được coi là 0.")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = {
        val s = score.toDoubleOrNull(); val t = stars.toDoubleOrNull(); val p = price.takeIf { it.isNotBlank() }?.toDoubleOrNull()
        if (s == null || s !in 0.0..10.0 || t == null || t !in 0.0..5.0 || (price.isNotBlank() && (p == null || !p.isFinite() || p <= 0))) error = "Nhập điểm, sao và giá hợp lệ."
        else onApply(s, t, p)
    }) { Text("Áp dụng") } }, dismissButton = { TextButton(onClick = { onApply(0.0, 0.0, null) }) { Text("Xóa bộ lọc") } })
}
