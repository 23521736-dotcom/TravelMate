package com.example.travelmate.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.example.travelmate.ui.viewmodel.SyncStatusViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncStatusScreen(onBack: () -> Unit, onPhotos: () -> Unit, viewModel: SyncStatusViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val owner = LocalLifecycleOwner.current
    var conflict by remember { mutableStateOf<com.example.travelmate.domain.repository.PendingSyncItem?>(null) }
    conflict?.let { item ->
        AlertDialog(
            onDismissRequest = { conflict = null },
            title = { Text("Bỏ bản sửa đang xung đột?") },
            text = { Text("Thay đổi đang chờ của mục này sẽ bị bỏ. Mở lại để tải bản trên máy chủ.") },
            confirmButton = { TextButton(onClick = { conflict = null; viewModel.discardConflict(item) }) { Text("Bỏ bản chờ") } },
            dismissButton = { TextButton(onClick = { conflict = null }) { Text("Hủy") } }
        )
    }
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (isActive) { viewModel.refresh(); delay(5000) } } }
    Scaffold(topBar = { TopAppBar(title = { Text("Trạng thái đồng bộ") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Các thao tác đã lưu trên máy và đang chờ cập nhật máy chủ.") }
            if (state.busy && state.data == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            state.data?.let { data ->
                item { Text("${data.pending.size} thao tác đang chờ", style = MaterialTheme.typography.titleLarge) }
                item { Text(when (data.workerState) { "RUNNING" -> "Đang đồng bộ"; "ENQUEUED", "BLOCKED" -> "Đã xếp hàng, đang chờ mạng hoặc lượt xử lý"; "FAILED" -> "Lần xử lý trước chưa thành công"; "SUCCEEDED" -> "Lượt đồng bộ trước đã hoàn tất"; else -> "Chưa có tác vụ đang chạy" }) }
                if (state.requested) item { Text("Đã gửi yêu cầu. Nếu chưa có mạng, ứng dụng sẽ chờ kết nối.") }
                item { Button(onClick = viewModel::retry, enabled = !state.busy) { Text("Yêu cầu đồng bộ lại") } }
                if (data.pending.isEmpty()) item { Text("Không có thay đổi chuyến đi, chi tiêu hoặc đánh giá đang chờ trên máy.") }
                items(data.pending, key = { it.kind + it.id }) { row -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                    Text(row.title.ifBlank { row.kind })
                    Text(row.kind + " • " + when(row.action) { "PENDING_CREATE" -> "Chờ tạo"; "PENDING_DELETE" -> "Chờ xóa"; "CONFLICT" -> "Xung đột, cần kiểm tra"; else -> "Chờ cập nhật" }, style = MaterialTheme.typography.bodySmall)
                    if (row.action == "CONFLICT") TextButton(onClick = { conflict = row }) { Text("Xử lý bản chờ") }
                } } }
                item { HorizontalDivider(); Text("Ảnh chưa tải xong: ${data.pendingPhotos}", Modifier.padding(top = 12.dp)); TextButton(onClick = onPhotos) { Text("Mở thư viện ảnh để xử lý") } }
                item { Text("Chỗ ở dùng Firestore trực tiếp. Ảnh có hàng chờ tải riêng; màn hình này không báo đã đồng bộ ảnh chỉ vì tác vụ chi tiêu hoàn tất.", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
