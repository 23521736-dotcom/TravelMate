package com.example.travelmate.ui.screen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayText

enum class StayAlert { OUTSIDE_TRIP, OVER_BUDGET, REMOVE }

@Composable
fun StayAlertDialog(alert: StayAlert, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val destructive = alert == StayAlert.REMOVE || alert == StayAlert.OVER_BUDGET
    val accent = if (destructive) Color(0xFFC62828) else BluePrimary
    val title = when (alert) {
        StayAlert.OUTSIDE_TRIP -> "Ngày nằm ngoài chuyến đi"
        StayAlert.OVER_BUDGET -> "Vượt ngân sách"
        StayAlert.REMOVE -> "Xóa chỗ ở này?"
    }
    val detail = when (alert) {
        StayAlert.OUTSIDE_TRIP -> "Ngày trả phòng 12 Th12 nằm ngoài chuyến đi, kết thúc vào ngày 10 Th12."
        StayAlert.OVER_BUDGET -> "Lần lưu này vượt ngân sách còn lại 300,000 đ."
        StayAlert.REMOVE -> "Check-in/check-out trong lịch trình và chi phí 1,950,000 đ cũng sẽ được gỡ."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Surface(color = accent.copy(alpha = .12f), shape = CircleShape) { Icon(if (alert == StayAlert.REMOVE) Icons.Default.Delete else Icons.Default.Warning, null, tint = accent, modifier = Modifier.padding(12.dp)) } },
        title = { Text(title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = { Text(detail, fontSize = 13.sp, color = GrayText, textAlign = TextAlign.Center) },
        confirmButton = { Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = accent)) { Text(if (alert == StayAlert.REMOVE) "Xóa" else "Vẫn lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy", color = BluePrimary) } },
        containerColor = Color.White,
        shape = RoundedCornerShape(22.dp)
    )
}
