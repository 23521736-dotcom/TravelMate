package com.example.travelmate.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import com.example.travelmate.BuildConfig
import com.example.travelmate.domain.model.GeoPoint
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

data class MapPin(val id: String, val title: String, val point: GeoPoint, val number: String? = null, val color: Int = 0xFF1565C0.toInt())
data class MapLine(val points: List<GeoPoint>, val color: Int = 0xFF2196F3.toInt())

/** A single MapView per composition; no REST calls on camera movement or recomposition. */
@Composable
fun GoongMap(
    pins: List<MapPin>,
    modifier: Modifier = Modifier,
    route: List<GeoPoint> = emptyList(),
    onPinClick: (String) -> Unit = {},
    onPointSelected: (GeoPoint) -> Unit = {},
    onLoaded: () -> Unit = {},
    lines: List<MapLine> = emptyList(),
    focusedPinId: String? = null,
    fitKey: Int = 0
) {
    val availability = MapFeatureAvailability.current()
    if (!availability.mapReady) {
        Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) { MapFeatureNotice(availability) }
        return
    }
    if (pins.isEmpty() && route.isEmpty()) {
        Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) {
            FeatureNotice("Chưa có vị trí để hiển thị", "Các kết quả chưa có tọa độ. Bạn có thể quay lại danh sách để xem thông tin.")
        }
        return
    }
    var attempt by remember { mutableIntStateOf(0) }
    key(attempt) { NativeGoongMap(pins, modifier, route, onPinClick, onPointSelected, onRetry = { attempt++ }, onLoaded = onLoaded,
        lines = lines, focusedPinId = focusedPinId, fitKey = fitKey) }
}

@Composable
private fun NativeGoongMap(
    pins: List<MapPin>, modifier: Modifier, route: List<GeoPoint>,
    onPinClick: (String) -> Unit, onPointSelected: (GeoPoint) -> Unit, onRetry: () -> Unit, onLoaded: () -> Unit,
    lines: List<MapLine>, focusedPinId: String?, fitKey: Int
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pinClick by rememberUpdatedState(onPinClick)
    val pointSelected by rememberUpdatedState(onPointSelected)
    val loadedCallback by rememberUpdatedState(onLoaded)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var cameraRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(map) {
        val listener = MapLibreMap.OnCameraMoveListener { cameraRevision++ }
        map?.addOnCameraMoveListener(listener)
        onDispose { map?.removeOnCameraMoveListener(listener) }
    }
    LaunchedEffect(loaded) {
        if (!loaded) { delay(20_000); failed = true }
    }
    val view = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply { onCreate(null) }
    }
    DisposableEffect(view, lifecycle) {
        var active = true
        var started = false
        var resumed = false
        fun start() { if (!started) { view.onStart(); started = true } }
        fun resume() { start(); if (!resumed) { view.onResume(); resumed = true } }
        fun pause() { if (resumed) { view.onPause(); resumed = false } }
        fun stop() { pause(); if (started) { view.onStop(); started = false } }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_RESUME -> resume()
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) resume()
        else if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        view.addOnDidFailLoadingMapListener { if (active) failed = true }
        view.getMapAsync { ready ->
            if (!active) return@getMapAsync
            map = ready
            ready.setOnMarkerClickListener { marker ->
                marker.snippet?.let { pinClick(it) }; true
            }
            ready.addOnMapLongClickListener { point ->
                pointSelected(GeoPoint(point.latitude, point.longitude)); true
            }
            val key = android.net.Uri.encode(BuildConfig.GOONG_MAP_TILES_KEY)
            ready.setStyle("https://tiles.goong.io/assets/goong_map_web.json?api_key=$key") {
                if (active) { loaded = true; failed = false; loadedCallback() }
            }
        }
        onDispose {
            active = false
            lifecycle.removeObserver(observer)
            stop()
            view.onDestroy()
        }
    }
    LaunchedEffect(map, loaded, pins, route, lines, fitKey) {
        val ready = map ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        ready.clear()
        pins.filter { it.number == null }.forEach { pin ->
            ready.addMarker(MarkerOptions().position(LatLng(pin.point.latitude, pin.point.longitude)).title(pin.title).snippet(pin.id))
        }
        if (route.size > 1) ready.addPolyline(PolylineOptions().addAll(route.map { LatLng(it.latitude, it.longitude) }).color(android.graphics.Color.rgb(33, 150, 243)).width(4f))
        lines.filter { it.points.size > 1 }.forEach { line -> ready.addPolyline(PolylineOptions().addAll(line.points.map { LatLng(it.latitude, it.longitude) }).color(line.color).width(4f)) }
        val points = (pins.map { it.point } + route).distinct()
        if (points.size > 1) ready.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(points.map { LatLng(it.latitude, it.longitude) }).build(), 70))
        else points.firstOrNull()?.let { ready.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 14.0)) }
    }
    LaunchedEffect(map, loaded, focusedPinId) {
        if (loaded) pins.firstOrNull { it.id == focusedPinId }?.let { pin ->
            map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pin.point.latitude, pin.point.longitude), 15.0))
        }
    }
    val density = LocalDensity.current
    Box(modifier.clipToBounds()) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        // Compose overlays avoid the emulator OpenGL symbol-rendering issue for itinerary numbers.
        // Group equal coordinates so every activity remains selectable in the list.
        if (loaded && !failed) {
            val revision = cameraRevision
            pins.filter { it.number != null }.groupBy { it.point }.forEach { (point, group) ->
                val screen = remember(map, point, revision, fitKey, lines) { map?.projection?.toScreenLocation(LatLng(point.latitude, point.longitude)) }
                if (screen != null) Surface(
                    modifier = Modifier.offset { IntOffset(screen.x.toInt() - with(density) { 24.dp.roundToPx() }, screen.y.toInt() - with(density) { 18.dp.roundToPx() }) }
                        .clickable { pinClick(group.first().id) },
                    color = Color(group.first().color), contentColor = Color.White, shape = MaterialTheme.shapes.small,
                    border = androidx.compose.foundation.BorderStroke(if (group.any { it.id == focusedPinId }) 3.dp else 1.dp, Color.White)
                ) { Text(group.joinToString("/") { it.number.orEmpty() }, modifier = Modifier.padding(6.dp), style = MaterialTheme.typography.labelMedium) }
            }
        }
        if (!loaded || failed) Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (failed) {
                    Text("Chưa tải được bản đồ", style = MaterialTheme.typography.titleMedium)
                    Text("Kiểm tra kết nối rồi thử lại. Thông tin địa điểm vẫn được giữ nguyên.", modifier = Modifier.padding(vertical = 10.dp))
                    TextButton(onClick = onRetry) { Text("Thử tải lại") }
                } else {
                    CircularProgressIndicator()
                    Text("Đang tải bản đồ…", modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}
