package com.example.travelmate.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.example.travelmate.domain.model.Notification
import com.example.travelmate.ui.screen.components.*
import com.example.travelmate.ui.theme.*
import com.example.travelmate.ui.viewmodel.NotificationViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen(onBackClick: () -> Unit, onNotificationClick: (String) -> Unit, viewModel: NotificationViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    var unread by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf("Tất cả") }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val rows = state.notifications.filter { (!unread || !it.isRead) && (kind == "Tất cả" || it.type == kind) }
    androidx.activity.compose.BackHandler(selecting) { selecting = false; selected = emptyList() }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Xóa thông báo đã chọn?") },
        text = { Text("Chỉ xóa các thông báo đã chọn, không xóa chuyến đi hoặc dữ liệu liên quan.") },
        confirmButton = { TextButton(onClick = { viewModel.delete(selected); selected = emptyList(); confirm = false }) { Text("Xóa") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Hủy") } })
    Scaffold(topBar = { TopAppBar(title = { Text("Thông báo", fontWeight = FontWeight.Bold) },
        navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } },
        actions = {
            TextButton(enabled = !state.busy, onClick = viewModel::markAllAsRead) { Text("Đọc tất cả") }
            IconButton(onClick = { selecting = !selecting; selected = emptyList() }) { Icon(Icons.Default.Checklist, "Chọn thông báo") }
        }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!unread, { unread = false }, label = { Text("Tất cả") })
                FilterChip(unread, { unread = true }, label = { Text("Chưa đọc") })
                if (selecting) TextButton(enabled = selected.isNotEmpty() && !state.busy, onClick = { confirm = true }) { Text("Xóa "+selected.size) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("Tất cả") + state.notifications.map { it.type }.distinct()).forEach { type ->
                    FilterChip(kind == type, { kind = type }, label = { Text(when(type) { "budget", "monthly_budget" -> "Ngân sách"; "trip_start" -> "Nhắc chuyến"; "review" -> "Đánh giá"; "role_change" -> "Thành viên"; "Tất cả" -> "Mọi loại"; else -> "Thông tin" }) })
                }
            }
            if (state.isLoading || state.loadingMore || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { message -> Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::refresh) { Text("Thử lại") }
            } }
            if (rows.isEmpty() && !state.isLoading) Text(if (state.error != null) "Chưa tải được thông báo." else "Không có thông báo phù hợp.", Modifier.padding(24.dp))
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rows, key = Notification::id) { notice -> Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) Checkbox(notice.id in selected, { checked -> selected = if (checked) (selected + notice.id).distinct() else selected - notice.id })
                    Box(Modifier.weight(1f)) { NotificationItem(notice) {
                        if (selecting) selected = if (notice.id in selected) selected - notice.id else selected + notice.id else onNotificationClick(notice.id)
                    } }
                } }
                if (state.more) item { TextButton(enabled = !state.loadingMore, onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) { Text("Tải thêm thông báo") } }
            }
        }
    }
}

@Composable
fun NotificationItem(notif: Notification, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (!notif.isRead) androidx.compose.foundation.BorderStroke(1.dp, BluePrimary.copy(alpha = 0.1f)) else null,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val config = getNotifConfig(notif.type)
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = config.bgColor
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(config.icon, contentDescription = null, tint = config.tint, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = notif.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(text = notif.message, color = GrayText, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                Text(
                    text = formatTimestamp(notif.timestamp),
                    color = GrayText.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (!notif.isRead) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(BluePrimary))
            }
        }
    }
}

@Composable
fun EmptyNotificationsPlaceholder() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.NotificationsNone, contentDescription = null, modifier = Modifier.size(80.dp), tint = GrayBorder)
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "Bạn không có thông báo nào", color = GrayText)
    }
}
