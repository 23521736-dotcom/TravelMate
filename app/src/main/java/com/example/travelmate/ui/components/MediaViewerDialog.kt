package com.example.travelmate.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.travelmate.domain.model.MediaPhoto
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaViewerDialog(
    photos: List<MediaPhoto>, initialKey: String, busy: Boolean,
    onDismiss: () -> Unit, onPage: (Int) -> Unit, canEdit: (MediaPhoto) -> Boolean,
    onDelete: (MediaPhoto) -> Unit, onCaption: (MediaPhoto, String) -> Unit,
    onOpenTrip: (String) -> Unit, onDownload: (MediaPhoto) -> Unit, onShare: (MediaPhoto) -> Unit
) {
    val pager = rememberPagerState(initialPage = photos.indexOfFirst { it.key == initialKey }.coerceAtLeast(0), pageCount = { photos.size })
    var info by rememberSaveable { mutableStateOf(false) }
    if (photos.isEmpty()) return
    val currentIndex = pager.currentPage.coerceIn(0, photos.lastIndex)
    val current = photos[currentIndex]
    LaunchedEffect(pager.currentPage, photos.size) {
        if (pager.currentPage != currentIndex) pager.scrollToPage(currentIndex)
        onPage(currentIndex)
    }
    if (info) {
        var caption by rememberSaveable(current.key) { mutableStateOf(current.caption) }
        AlertDialog(onDismissRequest = { info = false }, title = { Text("Thông tin ảnh") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Chuyến đi: ${current.tripName}")
                Text("Người tải: ${current.uploadedByName?.takeIf { it.isNotBlank() } ?: "Chưa có thông tin"}")
                Text("Tải lên: " + (current.createdAt?.let { SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.US).format(Date(it)) } ?: "Chưa có thông tin cho ảnh cũ"))
                Text("Tên file: ${current.fileName ?: "Chưa có thông tin"}")
                if (current.width != null && current.height != null) Text("Kích thước: ${current.width} × ${current.height}")
                current.sizeBytes?.let { Text("Dung lượng: ${it / 1024} KB") }
                OutlinedTextField(caption, { caption = it.take(1000) }, label = { Text("Chú thích") }, readOnly = !canEdit(current), modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { info = false; onDismiss(); onOpenTrip(current.tripId) }) { Text("Mở chuyến đi nguồn") }
            }
        }, confirmButton = { TextButton(onClick = { if (canEdit(current)) onCaption(current, caption); info = false }, enabled = !busy) { Text(if (canEdit(current)) "Lưu chú thích" else "Đóng") } },
            dismissButton = { TextButton(onClick = { info = false }) { Text("Hủy") } })
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${currentIndex + 1}/${photos.size}", Modifier.weight(1f), color = Color.White, maxLines = 1)
                IconButton(onClick = { info = true }) { Icon(Icons.Default.Info, "Thông tin ảnh", tint = Color.White) }
                IconButton(enabled = !busy, onClick = { onShare(current) }) { Icon(Icons.Default.Share, "Chia sẻ ảnh", tint = Color.White) }
                IconButton(enabled = !busy, onClick = { onDownload(current) }) { Icon(Icons.Default.Download, "Tải ảnh về", tint = Color.White) }
                if (canEdit(current)) IconButton(enabled = !busy, onClick = { onDelete(current) }) { Icon(Icons.Default.Delete, "Xóa ảnh này", tint = Color.White) }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Đóng ảnh", tint = Color.White) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (current.caption.isNotBlank()) Text(current.caption, Modifier.padding(12.dp), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(current.tripName, Modifier.padding(horizontal = 12.dp), color = Color.LightGray, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { photos[it].key }) { index ->
                val photo = photos[index]
                var scale by remember(photo.key) { mutableFloatStateOf(1f) }
                var translation by remember(photo.key) { mutableStateOf(Offset.Zero) }
                val transform = rememberTransformableState { zoom, pan, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    translation = if (scale == 1f) Offset.Zero else translation + pan
                }
                Box(Modifier.fillMaxSize().transformable(transform, canPan = { scale > 1f })
                    .pointerInput(photo.key) { detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; translation = Offset.Zero }) }, contentAlignment = Alignment.Center) {
                    var retries by remember(photo.key) { mutableIntStateOf(0) }
                    key(retries) {
                        SubcomposeAsyncImage(photo.url, "Ảnh ${index + 1} của chuyến ${photo.tripName}",
                            Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = translation.x; translationY = translation.y }, contentScale = ContentScale.Fit,
                            loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } },
                            error = { Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Chưa tải được ảnh", color = Color.White)
                                TextButton(onClick = { retries++ }) { Text("Thử tải lại") }
                            } })
                    }
                }
            }
        }
    }
}
