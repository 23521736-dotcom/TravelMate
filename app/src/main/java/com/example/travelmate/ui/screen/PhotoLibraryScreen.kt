package com.example.travelmate.ui.screen

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.SubcomposeAsyncImage
import com.example.travelmate.domain.model.MediaPhoto
import com.example.travelmate.ui.components.MediaViewerDialog
import com.example.travelmate.ui.viewmodel.PhotoLibraryViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PhotoLibraryScreen(
    tripId: String? = null,
    onBackClick: () -> Unit = {},
    onOpenTrip: (String) -> Unit = {},
    embedded: Boolean = false,
    onOpenLibrary: () -> Unit = {},
    viewModel: PhotoLibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var albumsTab by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var viewerKey by rememberSaveable { mutableStateOf<String?>(null) }
    var viewerIndex by rememberSaveable { mutableIntStateOf(0) }
    var deleteKeys by rememberSaveable { mutableStateOf(listOf<String>()) }
    var chooseUploadAlbum by rememberSaveable { mutableStateOf(false) }
    var uploadTrip by rememberSaveable { mutableStateOf<String?>(null) }
    var downloadKey by rememberSaveable { mutableStateOf<String?>(null) }
    val picked = state.photos.filter { it.key in selected }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        uploadTrip?.let { if (uris.isNotEmpty()) viewModel.upload(context, it, uris) }
    }
    val download = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val photo = state.photos.find { it.key == downloadKey }
        if (uri != null && photo != null) viewModel.export(context, photo, uri)
        downloadKey = null
    }
    fun share(photos: List<MediaPhoto>) = viewModel.share(context, photos) { uris ->
        val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first()) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newRawUri("Ảnh TravelMate", uris.first()).also { clip -> uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) } }
        }
        context.startActivity(Intent.createChooser(intent, "Chia sẻ ảnh"))
    }
    LaunchedEffect(tripId) { viewModel.open(tripId) }
    LaunchedEffect(state.photos) {
        selected = selected.filter { key -> state.photos.any { it.key == key } }
        if (viewerKey != null && state.photos.none { it.key == viewerKey }) viewerKey = state.photos.getOrNull(viewerIndex.coerceAtMost((state.photos.size - 1).coerceAtLeast(0)))?.key
    }
    BackHandler(selecting) { selecting = false; selected = emptyList() }
    if (chooseUploadAlbum) AlertDialog(onDismissRequest = { chooseUploadAlbum = false }, title = { Text("Thêm ảnh vào chuyến đi") },
        text = { Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            val editable = state.albums.filter { it.canEdit }
            if (editable.isEmpty()) Text("Bạn cần một chuyến có quyền chỉnh sửa để thêm ảnh.")
            editable.forEach { album -> TextButton(onClick = {
                chooseUploadAlbum = false; uploadTrip = album.tripId
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(album.name) } }
        } }, confirmButton = { TextButton(onClick = { chooseUploadAlbum = false }) { Text("Đóng") } })
    val toDelete = state.photos.filter { it.key in deleteKeys }
    if (deleteKeys.isNotEmpty()) AlertDialog(onDismissRequest = { deleteKeys = emptyList() }, title = { Text("Xóa ${toDelete.size} ảnh?") },
        text = { Text("Ảnh sẽ bị xóa khỏi thư viện chuyến đi và file do ứng dụng lưu sẽ được dọn nếu không còn dùng làm ảnh bìa hoặc ảnh hoạt động. Ảnh gốc trên điện thoại vẫn được giữ. Thao tác không có thùng rác.") },
        confirmButton = { TextButton(enabled = !state.operation, onClick = { viewModel.delete(toDelete); deleteKeys = emptyList() }) { Text("Xóa ảnh", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { deleteKeys = emptyList() }) { Text("Hủy") } })
    if (viewerKey != null && state.photos.isNotEmpty()) MediaViewerDialog(
        photos = state.photos, initialKey = viewerKey!!, busy = state.operation,
        onDismiss = { viewerKey = null }, onPage = { viewerIndex = it; viewerKey = state.photos.getOrNull(it)?.key },
        canEdit = state::canEdit, onDelete = { deleteKeys = listOf(it.key) },
        onCaption = viewModel::caption, onOpenTrip = onOpenTrip,
        onDownload = { downloadKey = it.key; download.launch(it.fileName ?: "TravelMate.jpg") }, onShare = { share(listOf(it)) })

    Scaffold(topBar = {
        TopAppBar(title = { Column {
            Text(if (selecting) "Đã chọn ${selected.size} ảnh" else if (embedded) "Ảnh chuyến đi" else "Thư viện ảnh", fontWeight = FontWeight.Bold)
            if (!selecting && !embedded) Text("Từ các chuyến đi bạn được xem", style = MaterialTheme.typography.labelSmall)
        } }, navigationIcon = { if (!embedded) IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } }, actions = {
            if (selecting) TextButton(onClick = { selecting = false; selected = emptyList() }) { Text("Xong") }
            else {
                IconButton(onClick = { viewModel.open(state.scopeTripId, true) }, enabled = !state.loading && !state.operation) { Icon(Icons.Default.Refresh, "Tải lại thư viện") }
                if (embedded) IconButton(onClick = onOpenLibrary) { Icon(Icons.Default.PhotoLibrary, "Mở thư viện chung") }
                IconButton(enabled = !state.operation && state.albums.any { it.canEdit }, onClick = {
                    val target = state.scopeTripId?.takeIf { id -> state.albums.any { it.tripId == id && it.canEdit } }
                    if (target == null) chooseUploadAlbum = true else { uploadTrip = target; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }) { Icon(Icons.Default.AddPhotoAlternate, "Thêm ảnh") }
            }
        })
    }, bottomBar = {
        if (selecting) Surface(shadowElevation = 4.dp) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { selected = state.photos.filter(state::canEdit).map { it.key } }) { Text("Chọn tất cả đã tải") }
            IconButton(enabled = picked.isNotEmpty() && !state.operation, onClick = { share(picked) }) { Icon(Icons.Default.Share, "Chia sẻ ảnh đã chọn") }
            IconButton(enabled = picked.isNotEmpty() && !state.operation && picked.all(state::canEdit), onClick = { deleteKeys = picked.map { it.key } }) { Icon(Icons.Default.Delete, "Xóa ảnh đã chọn", tint = MaterialTheme.colorScheme.error) }
        } }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!embedded) {
                TabRow(selectedTabIndex = if (albumsTab) 1 else 0) {
                    Tab(!albumsTab, { albumsTab = false }, text = { Text("Tất cả ảnh") })
                    Tab(albumsTab, { albumsTab = true }, text = { Text("Album theo chuyến") })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(state.scopeTripId == null, { viewModel.open(null); selected = emptyList() }, label = { Text("Tất cả chuyến") })
                    state.albums.forEach { album -> FilterChip(state.scopeTripId == album.tripId, { viewModel.open(album.tripId); selected = emptyList() }, label = { Text(album.name, maxLines = 1) }) }
                }
            }
            if (state.loading || state.loadingMore || state.operation) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.operation) Text(state.progress, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
            state.message?.let { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.primary) }
            state.error?.let { error -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !state.operation, onClick = { viewModel.open(state.scopeTripId, true) }) { Text("Thử lại") }
            } }
            val queued = state.uploads.filter { state.scopeTripId == null || it.tripId == state.scopeTripId }
            if (queued.isNotEmpty()) Card(Modifier.fillMaxWidth().padding(8.dp)) { Column(Modifier.padding(12.dp)) {
                Text("${queued.size} ảnh chưa tải xong", fontWeight = FontWeight.Bold)
                Text("Có thể thử lại khi kết nối ổn định hoặc bỏ từng ảnh lỗi.", style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !state.operation, onClick = { viewModel.retryUploads(context) }) { Text("Thử tải lại ảnh") }
                queued.take(3).forEachIndexed { index, draft -> TextButton(enabled = !state.operation, onClick = { viewModel.discardUpload(draft) }) { Text("Bỏ ảnh chờ ${index + 1}") } }
            } }
            if (state.pendingDeletes.isNotEmpty()) TextButton(enabled = !state.operation, onClick = { viewModel.delete(state.pendingDeletes) }) { Text("Thử lại ${state.pendingDeletes.size} thao tác xóa chưa hoàn tất") }
            if (albumsTab && !embedded) {
                LazyVerticalGrid(GridCells.Adaptive(150.dp), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.albums, key = { it.tripId }) { album -> ElevatedCard(onClick = { albumsTab = false; viewModel.open(album.tripId) }) {
                        SubcomposeAsyncImage(album.coverUrl, "Album ${album.name}", Modifier.fillMaxWidth().aspectRatio(1.4f), contentScale = ContentScale.Crop,
                            error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Default.PhotoAlbum, null) } })
                        Column(Modifier.padding(12.dp)) { Text(album.name, fontWeight = FontWeight.Bold, maxLines = 2); Text("${album.photoCount} ảnh", style = MaterialTheme.typography.bodySmall) }
                    } }
                }
            } else if (state.photos.isEmpty() && !state.loading && !state.more) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.PhotoLibrary, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(if (state.error == null) "Chưa có ảnh trong thư viện này" else "Chưa tải được ảnh", fontWeight = FontWeight.Bold)
                    Text("Ảnh bạn thêm vào chuyến đi sẽ xuất hiện tại đây.")
                } }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.photos.size} ảnh đã tải", style = MaterialTheme.typography.bodySmall)
                    if (!selecting) TextButton(onClick = { selecting = true }) { Text("Chọn ảnh") }
                }
                LazyVerticalGrid(GridCells.Adaptive(105.dp), contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.photos.groupBy { it.createdAt?.let { date -> SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(date)) } ?: "Ảnh cũ • chưa có ngày tải" }.forEach { (date, rows) ->
                        item(key = "day_$date", span = { GridItemSpan(maxLineSpan) }) { Text(date, Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.labelLarge) }
                        items(rows, key = MediaPhoto::key) { photo ->
                            Box(Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant)
                                .semantics { contentDescription = "Ảnh chuyến ${photo.tripName}" }.combinedClickable(
                                onClick = { if (selecting && state.canEdit(photo)) selected = if (photo.key in selected) selected - photo.key else selected + photo.key
                                    else if (!selecting) { viewerIndex = state.photos.indexOf(photo); viewerKey = photo.key } },
                                onLongClick = { if (state.canEdit(photo)) { selecting = true; selected = (selected + photo.key).distinct() } })) {
                                SubcomposeAsyncImage(photo.thumbnailUrl ?: photo.url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                                    loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp)) } },
                                    error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Default.BrokenImage, "Ảnh chưa tải được") } })
                                if (selecting && state.canEdit(photo)) Icon(if (photo.key in selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    if (photo.key in selected) "Đã chọn ảnh" else "Chưa chọn ảnh", Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp),
                                    tint = if (photo.key in selected) MaterialTheme.colorScheme.primary else Color.White)
                                if (!embedded && state.scopeTripId == null) Text(photo.tripName, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = .5f)).padding(4.dp),
                                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (state.more) item(key = "more_${state.photos.size}", span = { GridItemSpan(maxLineSpan) }) {
                        LaunchedEffect(state.photos.size) { if (!state.loading && state.error == null) viewModel.loadMore() }
                        TextButton(enabled = !state.loadingMore && !state.loading, onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) { Text("Tải thêm ảnh") }
                    }
                }
            }
        }
    }
}

