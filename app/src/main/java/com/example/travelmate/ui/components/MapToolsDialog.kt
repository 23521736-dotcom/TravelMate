package com.example.travelmate.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.travelmate.domain.model.GeoPoint
import com.example.travelmate.ui.viewmodel.MapToolsViewModel

@Composable
fun MapToolsDialog(target: MapPin, onDismiss: () -> Unit, candidates: List<MapPin> = emptyList(), viewModel: MapToolsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val availability = MapFeatureAvailability.current()
    val context = androidx.compose.ui.platform.LocalContext.current
    var permissionDenied by remember { mutableStateOf(false) }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        if (permissions.values.any { it }) { permissionDenied = false; viewModel.useCurrentLocation() }
        else permissionDenied = true
    }
    var address by remember(target.id) { mutableStateOf("") }
    var draft by remember(target.id) { mutableStateOf<GeoPoint?>(null) }
    LaunchedEffect(target.id) { viewModel.reset() }
    DisposableEffect(Unit) { onDispose { viewModel.reset() } }
    val originPin = state.origin?.let { MapPin("origin", "Điểm xuất phát", it) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(target.title, modifier = Modifier.weight(1f).padding(16.dp), maxLines = 2)
                    TextButton(onClick = onDismiss) { Text("Đóng") }
                }
                GoongMap((listOfNotNull(target, originPin, draft?.let { MapPin("draft", "Điểm đang chọn", it) }) + candidates).distinctBy { it.id }, Modifier.fillMaxWidth().weight(1f),
                    route = remember(state.route) { decodeRoute(state.route?.encodedPolyline.orEmpty()) },
                    onPointSelected = { draft = it })
                Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(12.dp)) {
                    if (!availability.routingReady && availability.mapReady) MapFeatureNotice(availability)
                    TextButton(onClick = { locationPermission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)) }, enabled = !state.loading) { Text("Dùng vị trí hiện tại") }
                    if (permissionDenied) Text("Chưa được cấp quyền vị trí. Bạn có thể nhập địa chỉ hoặc nhấn giữ bản đồ.")
                    if (permissionDenied) TextButton(onClick = {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:${context.packageName}")))
                    }) { Text("Mở cài đặt quyền vị trí") }
                    OutlinedTextField(value = address, onValueChange = { address = it }, enabled = availability.routingReady && !state.loading, maxLines = 3, label = { Text("Địa chỉ xuất phát") }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { viewModel.forward(address) }, enabled = availability.routingReady && !state.loading && address.trim().length >= 3) { Text("Tìm địa chỉ xuất phát") }
                    Text(state.originLabel)
                    draft?.let { point ->
                        TextButton(onClick = { viewModel.confirmOrigin(point); draft = null }, enabled = availability.routingReady && !state.loading) { Text("Dùng điểm vừa chọn làm xuất phát") }
                    }
                    Button(onClick = { viewModel.routeTo(target.point) }, enabled = availability.routingReady && !state.loading && state.origin != null) { Text("Xem đường đi bằng ô tô") }
                    if (state.origin == null && availability.routingReady) Text("Chọn điểm xuất phát trước khi xem đường đi.", style = MaterialTheme.typography.bodySmall)
                    if (candidates.size > 1) TextButton(onClick = { viewModel.compare(candidates.take(10).map { it.title to it.point }) }, enabled = availability.routingReady && !state.loading && state.origin != null) { Text("So sánh thời gian đến tối đa 10 chỗ ở") }
                    state.comparisons.forEach { (title, estimate) ->
                        Text(if (estimate == null) "$title: không có tuyến" else "$title: %.1f km • %.0f phút".format(estimate.meters / 1000, estimate.seconds / 60))
                    }
                    state.route?.estimate?.let { Text("%.1f km • %.0f phút".format(it.meters / 1000, it.seconds / 60)) }
                    if (state.route != null) TextButton(onClick = { viewModel.loadStaticRoute(target.point) }, enabled = availability.routingReady && !state.loading) { Text("Xem ảnh tuyến đường") }
                    state.staticImage?.let { bytes ->
                        coil.compose.AsyncImage(
                            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                .data(bytes).diskCachePolicy(coil.request.CachePolicy.DISABLED).build(),
                            contentDescription = "Ảnh tuyến đường Goong",
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                        )
                    }
                    if (state.loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.loadingLabel?.let { Text(it, modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall) }
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

/** Polyline5, matching Goong direction responses. Malformed geometry never crashes a screen. */
internal fun decodeRoute(encoded: String): List<GeoPoint> = runCatching {
    val result = mutableListOf<GeoPoint>()
    var index = 0
    var lat = 0
    var lng = 0
    fun read(): Int {
        var value = 0
        var shift = 0
        var part: Int
        do {
            require(index < encoded.length && shift <= 30)
            part = encoded[index++].code - 63
            require(part in 0..63)
            value = value or ((part and 31) shl shift)
            shift += 5
        } while (part >= 32)
        return if ((value and 1) != 0) (value shr 1).inv() else value shr 1
    }
    while (index < encoded.length) {
        lat += read(); lng += read()
        result.add(GeoPoint(lat / 100000.0, lng / 100000.0))
    }
    result
}.getOrDefault(emptyList())
