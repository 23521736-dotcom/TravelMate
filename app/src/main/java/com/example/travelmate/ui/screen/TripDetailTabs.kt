package com.example.travelmate.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.Expense
import com.example.travelmate.domain.model.ItineraryDay
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripActivity
import com.example.travelmate.domain.model.Stay
import com.example.travelmate.ui.components.TripBudgetContent
import com.example.travelmate.ui.components.ExpenseCategoryBreakdown
import com.example.travelmate.ui.components.moneyText
import com.example.travelmate.ui.theme.*
import com.example.travelmate.ui.screen.components.DetailCard
import java.text.SimpleDateFormat
import java.util.*

@Composable
internal fun OverviewTab(trip: com.example.travelmate.domain.model.Trip?, totalSpent: Double, expenses: List<Expense>, members: List<com.example.travelmate.domain.model.TripMember>, currentUserMember: com.example.travelmate.domain.model.TripMember?, canEdit: Boolean, onAddExpense: () -> Unit, onFindStay: () -> Unit, onAddActivity: () -> Unit, stays: List<Stay> = emptyList(), onViewWeather: () -> Unit = {}) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        DetailCard { TripBudgetContent(trip, expenses) }

        Spacer(modifier = Modifier.height(20.dp))

        StayOverviewCard(onFindStay = onFindStay, stay = stays.firstOrNull())

        Spacer(modifier = Modifier.height(20.dp))

        DetailCard {
            Text("Thống kê chi tiêu", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))
            ExpenseCategoryBreakdown(expenses, trip?.currency.orEmpty(), donut = true)
        }

        Spacer(Modifier.height(20.dp))

        DetailCard {
            Text("Thời tiết", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (!trip?.destinationId.isNullOrBlank()) TextButton(onClick = onViewWeather) { Text("Xem thời tiết hiện tại ở điểm đến") }
            else Text("Chưa liên kết địa điểm để tra cứu thời tiết.", color = GrayText, fontSize = 12.sp)
            Text("Thời tiết hiện tại không phải dự báo cho toàn bộ ngày trong chuyến.", style = MaterialTheme.typography.bodySmall, color = GrayText)
        }

        Spacer(Modifier.height(20.dp))

        // Quick Actions
        if (canEdit) {
            Text(text = "Thao tác nhanh", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionBtn(modifier = Modifier.weight(1f), icon = Icons.Default.Paid, label = "Thêm chi tiêu", color = OrangeLight, tint = OrangePrimary, onClick = onAddExpense)
                ActionBtn(modifier = Modifier.weight(1f), icon = Icons.Default.AddLocationAlt, label = "Thêm hoạt động", color = GreenLight, tint = GreenPrimary, onClick = onAddActivity)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Permission Info Hint
        currentUserMember?.let { member ->
            val permissionText = when(member.role) {
                com.example.travelmate.domain.model.TripMember.ROLE_OWNER -> "Bạn là trưởng nhóm. Bạn có toàn quyền quản lý thành viên và chuyến đi."
                com.example.travelmate.domain.model.TripMember.ROLE_EDITOR -> "Bạn là biên tập viên. Bạn có thể chỉnh sửa lịch trình và chi tiêu."
                else -> "Bạn là người xem. Bạn chỉ có thể xem thông tin chuyến đi."
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = BluePrimary.copy(alpha = 0.05f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = BluePrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = permissionText, fontSize = 12.sp, color = BluePrimary)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        Text(text = "Về chuyến đi này", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(text = trip?.description ?: "Chưa có mô tả.", fontSize = 14.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun ItineraryTab(
    itinerary: List<ItineraryDay>, 
    canEdit: Boolean,
    onAddActivityClick: (Int) -> Unit,
    onEditActivityClick: (Int, TripActivity) -> Unit,
    onToggleDone: (Int, String) -> Unit,
    onDeleteActivity: (Int, String) -> Unit,
    trip: Trip? = null,
    initialDay: Int = 0,
    initialMap: Boolean = false,
    onInitialMapConsumed: () -> Unit = {}
) {
    var selectedDayIndex by androidx.compose.runtime.saveable.rememberSaveable(trip?.id) { mutableIntStateOf(initialDay.coerceAtLeast(0)) }
    var showOptimization by remember { mutableStateOf(false) }
    var showItineraryMap by androidx.compose.runtime.saveable.rememberSaveable(trip?.id) { mutableStateOf(false) }
    LaunchedEffect(trip?.id, itinerary.size, initialMap) {
        if (trip != null) {
            selectedDayIndex = selectedDayIndex.coerceIn(0, (itinerary.size - 1).coerceAtLeast(0))
            if (initialMap) { showItineraryMap = true; onInitialMapConsumed() }
        }
    }
    if (showItineraryMap && trip != null) com.example.travelmate.ui.components.ItineraryMapDialog(trip, selectedDayIndex, onDismiss = { showItineraryMap = false })
    val optimizationContext = LocalContext.current
    if (showOptimization && trip != null) com.example.travelmate.ui.components.TripOptimizationDialog(
        trip, selectedDayIndex, onDismiss = { showOptimization = false },
        onSaved = { android.widget.Toast.makeText(optimizationContext, "Đã áp dụng phương án vào lịch trình", android.widget.Toast.LENGTH_SHORT).show() }
    )

    Column(modifier = Modifier.fillMaxSize()) {
        if (trip != null) TextButton(onClick = { showItineraryMap = true }) { Text("Xem bản đồ lịch trình") }
        if (canEdit && trip != null && itinerary.isNotEmpty()) TextButton(onClick = { showOptimization = true }) { Text("Tối ưu lộ trình ngày đang chọn") }
        if (itinerary.isEmpty()) {
            EmptyStateView(
                icon = Icons.AutoMirrored.Filled.EventNote,
                message = "Chưa có lịch trình cho chuyến đi này.",
                actionText = "Tạo lịch trình",
                onAction = { onAddActivityClick(0) }
            )
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(itinerary) { index, day ->
                    val calendar = Calendar.getInstance().apply { timeInMillis = day.date }
                    val dayOfWeek = SimpleDateFormat("EEE", Locale.US).format(calendar.time).uppercase()
                    val dayOfMonth = SimpleDateFormat("dd", Locale.US).format(calendar.time)
                    
                    Surface(
                        modifier = Modifier.width(75.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selectedDayIndex == index) BluePrimary else MaterialTheme.colorScheme.surface,
                        border = if (selectedDayIndex != index) androidx.compose.foundation.BorderStroke(1.dp, GrayBorder.copy(alpha = 0.5f)) else null,
                        onClick = { selectedDayIndex = index }
                    ) {
                        Column(modifier = Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = dayOfWeek, fontSize = 10.sp, color = if (selectedDayIndex == index) Color.White else GrayText, fontWeight = FontWeight.Bold)
                            Text(text = dayOfMonth, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = if (selectedDayIndex == index) Color.White else MaterialTheme.colorScheme.onSurface)
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (selectedDayIndex == index) Color.White else BluePrimary))
                            Text(text = "Day ${day.dayNumber}", fontSize = 10.sp, color = if (selectedDayIndex == index) Color.White else GrayText, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }

            itinerary.getOrNull(selectedDayIndex)?.let { currentDay ->
                val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(currentDay.date))
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(text = dateStr, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(text = "Ngày ${currentDay.dayNumber} • ${currentDay.activities.size} hoạt động", fontSize = 12.sp, color = GrayText)
                    }
                    if (canEdit) {
                        Button(onClick = { onAddActivityClick(selectedDayIndex) }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Text(" Thêm", color = Color.White)
                        }
                    }
                }

                if (currentDay.activities.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
                        Text(text = "Chưa có hoạt động nào.", color = GrayText)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
                        items(currentDay.activities) { activity ->
                            TimelineActivityItem(
                                activity = activity,
                                canEdit = canEdit,
                                onToggleDone = { onToggleDone(selectedDayIndex, activity.id) },
                                onDelete = { onDeleteActivity(selectedDayIndex, activity.id) },
                                onEdit = { onEditActivityClick(selectedDayIndex, activity) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineActivityItem(activity: TripActivity, canEdit: Boolean, onToggleDone: () -> Unit, onDelete: () -> Unit, onEdit: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = if (activity.timeFixed) activity.time else "~${activity.time}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GrayText)
            Spacer(modifier = Modifier.height(4.dp))
            IconButton(
                onClick = { if (canEdit) onToggleDone() }, 
                modifier = Modifier.size(24.dp),
                enabled = canEdit
            ) {
                Icon(
                    imageVector = if (activity.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, 
                    contentDescription = null, 
                    tint = if (activity.isDone) GreenPrimary else GrayBorder, 
                    modifier = Modifier.size(22.dp)
                )
            }
            Box(modifier = Modifier.width(2.dp).height(50.dp).background(GrayBorder))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Surface(
            modifier = Modifier.weight(1f).clickable { onEdit() }, 
            shape = RoundedCornerShape(16.dp), 
            border = androidx.compose.foundation.BorderStroke(1.dp, GrayBorder.copy(alpha = 0.5f)), 
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        if (activity.imageUrl != null) {
                            AsyncImage(model = activity.imageUrl, contentDescription = null, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                        } else {
                            Icon(
                                imageVector = when(activity.type) {
                                    "Di chuyển" -> Icons.Default.DirectionsCar
                                    "Ăn uống" -> Icons.Default.Restaurant
                                    "Lưu trú" -> Icons.Default.Hotel
                                    "Mua sắm" -> Icons.Default.ShoppingBag
                                    "Thư giãn" -> Icons.Default.BeachAccess
                                    "Tham quan" -> Icons.Default.Museum
                                    else -> Icons.Default.Map
                                },
                                contentDescription = null,
                                tint = BluePrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = activity.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = activity.location, fontSize = 12.sp, color = GrayText)
                }
                if (canEdit) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color.Red.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun TripExpensesTab(
    trip: com.example.travelmate.domain.model.Trip?, 
    totalSpent: Double, 
    expenses: List<Expense>, 
    canEdit: Boolean,
    onAddClick: () -> Unit,
    onEditExpense: (String) -> Unit = {},
    onDeleteExpense: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        DetailCard { TripBudgetContent(trip, expenses) }

        Spacer(modifier = Modifier.height(24.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Theo danh mục", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            if (canEdit) {
                Button(onClick = onAddClick, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Text(" Thêm", color = Color.White)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        if (expenses.isEmpty()) {
            EmptyStateView(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                message = "Chưa có chi tiêu nào.",
                actionText = "Thêm chi tiêu",
                onAction = onAddClick
            )
        } else {
            ExpenseCategoryBreakdown(expenses, trip?.currency.orEmpty(), donut = false)
            Spacer(modifier = Modifier.height(24.dp))
            expenses.forEach { expense ->
                ExpenseListItem(
                    category = expense.category, 
                    title = expense.description, 
                    amount = moneyText(expense.amount, expense.currency),
                    icon = Icons.Default.Payments,
                    canEdit = canEdit,
                    onClick = { onEditExpense(expense.id) },
                    onDelete = { onDeleteExpense(expense.id) }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun EmptyStateView(icon: ImageVector, message: String, actionText: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(64.dp), tint = GrayBorder)
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = message, color = GrayText, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (actionText != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onAction, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)) {
                Text(text = actionText)
            }
        }
    }
}

@Composable
private fun ActionBtn(modifier: Modifier, icon: ImageVector, label: String, color: Color, tint: Color, onClick: () -> Unit) {
    Surface(modifier = modifier.height(60.dp), color = color, shape = RoundedCornerShape(12.dp), onClick = onClick) {
        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ExpenseListItem(category: String, title: String, amount: String, icon: ImageVector, canEdit: Boolean, onDelete: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth().then(if (canEdit && onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, GrayBorder.copy(alpha = 0.5f)), shape = CircleShape, modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = GrayText, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(text = category, fontSize = 11.sp, color = GrayText)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(text = amount, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            if (onDelete != null && canEdit) {
                IconButton(onClick = onDelete, modifier = Modifier.size(20.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color.Red.copy(alpha = 0.4f), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
