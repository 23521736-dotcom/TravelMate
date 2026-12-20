package com.example.travelmate.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.viewmodel.HomeUiState
import com.example.travelmate.ui.viewmodel.HomeViewModel
import java.time.*
import java.time.format.DateTimeFormatter
import java.text.NumberFormat
import java.util.Locale

/** Navigation is separate so content can be tested without external services. */
data class HomeActions(
    val profile: () -> Unit = {}, val notifications: () -> Unit = {}, val search: () -> Unit = {},
    val destination: (String) -> Unit = {}, val trip: (String) -> Unit = {},
    val createTrip: () -> Unit = {}, val joinTrip: () -> Unit = {}, val allTrips: () -> Unit = {},
    val openSection: (String, Int, Int, Boolean) -> Unit = { _, _, _, _ -> },
    val addExpense: (String) -> Unit = {}, val selectTrip: (String) -> Unit = {}, val refresh: () -> Unit = {}
)

private enum class HomeFeature(val title: String, val icon: ImageVector, val tab: Int, val map: Boolean = false) {
    ITINERARY("Lịch trình", Icons.Default.EventNote, 1),
    MAP("Bản đồ", Icons.Default.Map, 1, true),
    STAYS("Chỗ ở", Icons.Default.Hotel, 2),
    EXPENSES("Chi tiêu", Icons.Default.AccountBalanceWallet, 3)
}

@Composable
fun HomeScreen(actions: HomeActions, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.start()
                Lifecycle.Event.ON_STOP -> viewModel.stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) viewModel.start()
        onDispose { owner.lifecycle.removeObserver(observer); viewModel.stop() }
    }
    HomeContent(state, actions.copy(selectTrip = viewModel::chooseTrip, refresh = viewModel::refreshData))
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions) {
    val now = Instant.ofEpochMilli(state.now).atZone(ZoneId.systemDefault())
    var showTripPicker by remember { mutableStateOf(false) }
    var requestedFeature by remember { mutableStateOf<HomeFeature?>(null) }
    fun openFeature(feature: HomeFeature) {
        val trip = state.selectedTrip
        if (trip != null) actions.openSection(trip.id, feature.tab, tripDayIndex(trip, now.toLocalDate()), feature.map)
        else { requestedFeature = feature; showTripPicker = true }
    }
    if (showTripPicker) HomeTripPicker(
        state = state, feature = requestedFeature,
        onDismiss = { showTripPicker = false; requestedFeature = null },
        onChoose = { trip ->
            actions.selectTrip(trip.id)
            requestedFeature?.let { feature ->
                actions.openSection(trip.id, feature.tab, tripDayIndex(trip, now.toLocalDate()), feature.map)
            }
            showTripPicker = false
            requestedFeature = null
        },
        onCreate = { showTripPicker = false; actions.createTrip() },
        onRefresh = actions.refresh
    )
    val personalized = remember(state.destinations, state.user?.interests) {
        homePersonalized(state.destinations, state.user?.interests.orEmpty())
    }
    val discovery = state.destinations.distinctBy { it.id }.filter { d -> personalized.none { it.id == d.id } }.take(6)
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                var photoFailed by remember(state.user?.photoUrl) { mutableStateOf(false) }
                Surface(onClick = actions.profile, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Text(state.user?.fullName?.takeIf { it.isNotBlank() }?.take(1)?.uppercase() ?: "T")
                        if (!state.user?.photoUrl.isNullOrBlank() && !photoFailed) AsyncImage(
                            model = state.user?.photoUrl, contentDescription = "Mở hồ sơ", modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop, onError = { photoFailed = true }
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(when (now.hour) { in 5..10 -> "Chào buổi sáng,"; in 11..13 -> "Chào buổi trưa,"; in 14..17 -> "Chào buổi chiều,"; else -> "Chào buổi tối," }, style = MaterialTheme.typography.bodySmall)
                    Text(state.user?.fullName?.takeIf { it.isNotBlank() } ?: "Bạn đồng hành", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = actions.refresh) { Icon(Icons.Default.Refresh, "Làm mới trang chủ") }
                IconButton(onClick = actions.notifications) {
                    BadgedBox(badge = {
                        if (state.unread > 0) Badge { Text(if (state.unread >= 100) "99+" else state.unread.toString()) }
                        else if (state.notificationError != null) Badge { Text("!") }
                    }) { Icon(Icons.Default.NotificationsNone, "Thông báo") }
                }
            }
        }
        item(key = "search") {
            Surface(onClick = actions.search, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null); Text("Tìm điểm đến", Modifier.padding(start = 12.dp))
                }
            }
        }
        item(key = "features") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeHeading("Chức năng chuyến đi", if (state.selectedTrip == null) "Chọn chuyến" else "Đổi chuyến") {
                    requestedFeature = null
                    showTripPicker = true
                }
                Text(state.selectedTrip?.let { "Đang xem: ${it.name}" } ?: "Chọn hoặc tạo chuyến để xem lịch trình, bản đồ, chỗ ở và chi tiêu.",
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                HomeFeature.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { feature ->
                            OutlinedCard(onClick = { openFeature(feature) }, modifier = Modifier.weight(1f),
                                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(feature.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                    Text(feature.title, Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "active-trip") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeHeading("Chuyến đi của bạn", "Xem tất cả", actions.allTrips)
                if (state.tripError != null) HomeNotice("Chưa cập nhật được chuyến đi. Nội dung đã tải có thể chưa mới nhất.", actions.refresh)
                when {
                    !state.tripsLoaded -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Đang tải chuyến đi…") }
                    state.selectedTrip != null -> HomeTripCard(state, now.toLocalDate(), actions)
                    state.trips.isNotEmpty() -> HomePanel {
                        Text("Chọn chuyến để xem nội dung", style = MaterialTheme.typography.titleMedium)
                        Text("Một số chuyến chưa có ngày hợp lệ. Bạn vẫn có thể chọn để xem hoặc cập nhật trong chi tiết chuyến đi.")
                        Button(onClick = { requestedFeature = null; showTripPicker = true }) { Text("Chọn chuyến đi") }
                    }
                    state.tripError == null -> HomePanel {
                        Text("Sẵn sàng cho chuyến đi tiếp theo?", style = MaterialTheme.typography.titleMedium)
                        Text("Tạo lịch trình hoặc tham gia chuyến đi cùng bạn bè.")
                        Button(onClick = actions.createTrip) { Text("Tạo chuyến đi") }
                        TextButton(onClick = actions.joinTrip) { Text("Tham gia bằng mã") }
                        state.trips.filter { calendarTripStatus(it.startDate, it.endDate, now.toInstant()) == Trip.STATUS_COMPLETED }
                            .maxByOrNull { it.endDate }?.let { recent ->
                                TextButton(onClick = { actions.trip(recent.id) }) { Text("Xem lại: ${recent.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                    }
                }
            }
        }
        state.selectedTrip?.let { trip ->
            val index = tripDayIndex(trip, now.toLocalDate())
            val day = trip.itinerary.getOrNull(index)
            val status = calendarTripStatus(trip.startDate, trip.endDate, now.toInstant())
            val ongoing = status == Trip.STATUS_ONGOING
            val reviewing = status == Trip.STATUS_COMPLETED || status == null
            val next = nextHomeActivity(day?.activities.orEmpty(), if (ongoing) now.hour * 60 + now.minute else null)
            item(key = "timeline-${trip.id}") {
                HomePanel {
                    HomeHeading(when { ongoing -> "Lịch trình hôm nay"; reviewing -> "Lịch trình đã lưu"; else -> "Lịch trình ngày đầu" }, "Xem", { actions.openSection(trip.id, 1, index, false) })
                    if (day == null || day.activities.isEmpty()) Text("Chưa có hoạt động cho ngày này. Mở lịch trình để lên kế hoạch.")
                    else {
                        if (reviewing) Text("Xem lại các hoạt động của ngày đầu chuyến đi.", style = MaterialTheme.typography.bodySmall)
                        else Text(next?.let { "Tiếp theo: ${it.time} · ${it.title}" } ?: "Không còn hoạt động sắp tới trong ngày.", color = MaterialTheme.colorScheme.primary)
                        day.activities.take(3).forEach { activity ->
                            Row(Modifier.fillMaxWidth().clickable { actions.openSection(trip.id, 1, index, false) }.padding(vertical = 8.dp)) {
                                Icon(if (activity.done) Icons.Default.CheckCircle else Icons.Default.Schedule, null, Modifier.size(20.dp))
                                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                    Text("${activity.time} · ${activity.title}", fontWeight = FontWeight.Medium)
                                    val place = activity.placeName ?: activity.location
                                    if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (day.activities.size > 3) Text("Còn ${day.activities.size - 3} hoạt động trong lịch trình", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "preparation-${trip.id}") {
                HomePanel {
                    Text(if (reviewing) "Lịch trình và địa điểm" else "Chuẩn bị cho chuyến đi", style = MaterialTheme.typography.titleMedium)
                    val activities = trip.itinerary.flatMap { it.activities }
                    if (activities.isEmpty()) TextButton(onClick = { actions.openSection(trip.id, 1, index, false) }) { Text("Lên lịch trình cho chuyến đi") }
                    val missing = activities.count { it.mapPoint() == null }
                    if (missing > 0) TextButton(onClick = { actions.openSection(trip.id, 1, index, false) }) { Text("Bổ sung vị trí cho $missing hoạt động") }
                    if (activities.isNotEmpty() && missing == 0) Text("Các hoạt động đã có vị trí để xem trên bản đồ.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { actions.openSection(trip.id, 1, index, true) }) { Text("Xem bản đồ lịch trình") }
                }
            }
            item(key = "stays-${trip.id}") {
                HomeStays(state, { actions.openSection(trip.id, 2, index, false) }, actions.refresh)
            }
            item(key = "budget-${trip.id}") {
                HomeBudget(state, trip, { actions.openSection(trip.id, 3, index, false) }, { actions.addExpense(trip.id) }, actions.refresh)
            }
        }
        item(key = "quick-actions") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.createTrip, modifier = Modifier.weight(1f)) { Text("Tạo chuyến đi") }
                OutlinedButton(onClick = actions.joinTrip, modifier = Modifier.weight(1f)) { Text("Nhập mã mời") }
            }
        }
        if (state.destinationsLoading) item(key = "discovery-loading") { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Đang tải điểm đến…") }
        if (state.destinationError != null) item(key = "discovery-error") { HomeNotice("Chưa tải được gợi ý điểm đến.", actions.refresh) }
        if (personalized.isNotEmpty()) item(key = "personalized") { HomeDestinations("Theo sở thích của bạn", personalized, actions.destination) }
        if (discovery.isNotEmpty()) item(key = "discovery") { HomeDestinations("Khám phá điểm đến", discovery, actions.destination) }
        if (!state.destinationsLoading && state.destinations.isEmpty() && state.destinationError == null) item(key = "discovery-empty") {
            TextButton(onClick = actions.search) { Text("Tìm điểm đến cho chuyến đi mới") }
        }
        if (state.savedOfflineDestinations.isNotEmpty()) item(key = "saved") {
            HomeDestinations("Địa điểm lưu trên thiết bị", state.savedOfflineDestinations.distinctBy { it.id }.take(4), actions.destination)
            Text("Thông tin đã lưu có thể xem khi mất mạng. Bản đồ và dữ liệu mới cần kết nối.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HomeTripCard(state: HomeUiState, today: LocalDate, actions: HomeActions) {
    val trip = state.selectedTrip ?: return
    val status = calendarTripStatus(trip.startDate, trip.endDate, Instant.ofEpochMilli(state.now))
    val index = tripDayIndex(trip, today)
    HomePanel {
        if (trip.coverImageUrl.isNotBlank()) AsyncImage(trip.coverImageUrl, null, Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        Text(homeTripStatus(trip, Instant.ofEpochMilli(state.now)), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        Text(trip.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (trip.destination.isNotBlank()) Text(trip.destination, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (status == null) "Cần cập nhật ngày trong chi tiết chuyến đi." else "${homeDate(trip.startDate)} – ${homeDate(trip.endDate)}", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { actions.openSection(trip.id, 1, index, false) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (status == Trip.STATUS_COMPLETED) "Xem lại lịch trình" else "Mở lịch trình")
            Spacer(Modifier.width(8.dp)); Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun HomeTripPicker(state: HomeUiState, feature: HomeFeature?, onDismiss: () -> Unit, onChoose: (Trip) -> Unit, onCreate: () -> Unit, onRefresh: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Chọn chuyến đi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(feature?.let { "Chọn chuyến để mở ${it.title.lowercase()}." } ?: "Lịch trình, chỗ ở và chi tiêu sẽ hiển thị theo chuyến bạn chọn.")
                if (!state.tripsLoaded) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Đang tải chuyến đi…") }
                else if (state.trips.isEmpty() && state.tripError == null) Text("Bạn chưa có chuyến đi. Tạo chuyến hoặc tham gia bằng mã mời để sử dụng các chức năng này.")
                if (state.tripError != null) HomeNotice("Chưa cập nhật được danh sách chuyến đi.", onRefresh)
                LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(state.trips.filter { it.id.isNotBlank() }, key = { it.id }) { trip ->
                        TextButton(onClick = { onChoose(trip) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(trip.name.ifBlank { "Chuyến đi chưa đặt tên" }, fontWeight = FontWeight.SemiBold)
                                Text(homeTripStatus(trip, Instant.ofEpochMilli(state.now)), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCreate) { Text("Tạo chuyến đi") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

@Composable
private fun HomeStays(state: HomeUiState, open: () -> Unit, refresh: () -> Unit) {
    HomePanel {
        HomeHeading("Chỗ ở đã lưu", "Xem", open)
        if (state.staysError != null) HomeNotice("Chưa tải được chỗ ở đã lưu.", refresh)
        when {
            !state.staysLoaded -> Text("Đang tải chỗ ở đã lưu…")
            state.staysError == null && state.stays.isEmpty() -> {
                Text("Chuyến này chưa lưu chỗ ở.")
                TextButton(onClick = open) { Text("Tìm và lưu lựa chọn chỗ ở") }
            }
            else -> state.stays.take(2).forEach { stay ->
                Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Hotel, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(stay.placeName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (stay.status == Stay.STATUS_BOOKED) "Bạn đánh dấu đã đặt" else "Lựa chọn đã lưu", style = MaterialTheme.typography.bodySmall)
                        if (stay.address.isNotBlank()) Text(stay.address, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (state.stays.size > 2) Text("Còn ${state.stays.size - 2} chỗ ở đã lưu", style = MaterialTheme.typography.bodySmall)
        if (state.stays.isNotEmpty()) Text("Lưu lựa chọn hoặc đánh dấu đã đặt không phải xác nhận đặt phòng với khách sạn.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HomeBudget(state: HomeUiState, trip: Trip, open: () -> Unit, add: () -> Unit, refresh: () -> Unit) {
    HomePanel {
        HomeHeading("Chi tiêu chuyến này", "Xem", open)
        if (state.expensesError != null) HomeNotice("Chưa cập nhật được chi tiêu.", refresh)
        if (!state.expensesLoaded) Text("Đang tải chi tiêu…")
        else if (state.expensesError == null || state.expenses.isNotEmpty()) {
            val totals = expenseTotals(state.expenses)
            if (totals.isEmpty()) Text("Chưa ghi nhận khoản chi.")
            totals.forEach { (currency, amount) -> Text("Đã chi: ${homeMoney(amount, currency)}", fontWeight = FontWeight.SemiBold) }
            if (trip.budgetAmount > 0 && trip.budgetAmount.isFinite()) {
                Text("Ngân sách: ${homeMoney(trip.budgetAmount, trip.currency)}")
                if (totals.keys.all { it == trip.currency.trim().uppercase() }) {
                    val remaining = trip.budgetAmount - totals.values.sum()
                    Text(if (remaining >= 0) "Còn lại: ${homeMoney(remaining, trip.currency)}" else "Vượt ngân sách: ${homeMoney(-remaining, trip.currency)}", color = if (remaining >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                } else Text("Các loại tiền được hiển thị riêng, chưa quy đổi để tính ngân sách còn lại.", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.canEdit) TextButton(onClick = add) { Icon(Icons.Default.Add, null); Text("Thêm khoản chi") }
    }
}

@Composable
private fun HomeDestinations(title: String, destinations: List<Destination>, open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(destinations, key = { it.id }) { destination ->
                ElevatedCard(onClick = { open(destination.id) }, modifier = Modifier.width(210.dp)) {
                    var failed by remember(destination.coverImage, destination.imageUrls) { mutableStateOf(false) }
                    val image = destination.coverImage?.takeIf { it.isNotBlank() } ?: destination.imageUrls.firstOrNull()
                    Box(Modifier.fillMaxWidth().height(120.dp).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Landscape, null, Modifier.size(36.dp))
                        if (!image.isNullOrBlank() && !failed) AsyncImage(image, destination.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
                    }
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(destination.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(destination.location, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (destination.reviewCount > 0) "★ ${destination.rating} · ${destination.reviewCount} đánh giá" else "Chưa có đánh giá", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePanel(content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun HomeHeading(title: String, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun HomeNotice(message: String, retry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = retry) { Text("Thử lại") }
    }
}

private fun homeDate(value: Long): String = Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
private fun homeTripStatus(trip: Trip, now: Instant): String = when (calendarTripStatus(trip.startDate, trip.endDate, now)) {
    Trip.STATUS_ONGOING -> "ĐANG DIỄN RA"
    Trip.STATUS_UPCOMING -> "SẮP KHỞI HÀNH"
    Trip.STATUS_COMPLETED -> "ĐÃ KẾT THÚC"
    else -> "CHƯA CÓ NGÀY HỢP LỆ"
}
private fun homeMoney(value: Double, currency: String): String = "${NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(value)} ${currency.trim().uppercase()}"
