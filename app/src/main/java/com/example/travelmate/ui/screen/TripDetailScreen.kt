package com.example.travelmate.ui.screen

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.travelmate.domain.model.Expense
import com.example.travelmate.domain.model.Trip
import com.example.travelmate.domain.model.TripActivity
import com.example.travelmate.domain.model.Stay
import com.example.travelmate.ui.theme.*
import com.example.travelmate.ui.viewmodel.TripDetailViewModel
import com.example.travelmate.ui.viewmodel.StayViewModel
import com.example.travelmate.ui.screen.components.DetailCard
import com.example.travelmate.ui.screen.components.ImageViewerDialog
import kotlinx.coroutines.launch
import com.example.travelmate.util.ImageCompressor
import java.util.*

@Composable
fun TripDetailScreen(
    tripId: String,
    onBackClick: () -> Unit,
    onEditClick: () -> Unit,
    onManageMembersClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onAddExpenseClick: () -> Unit,
    onEditExpenseClick: (String) -> Unit = {},
    onFindStayClick: () -> Unit,
    onPhotoLibraryClick: () -> Unit = {},
    onViewDestination: (String) -> Unit = {},
    onDeleteTripSuccess: () -> Unit,
    initialTab: Int = 0,
    initialDay: Int = 0,
    initialMap: Boolean = false,
    viewModel: TripDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val stayViewModel: StayViewModel = hiltViewModel()
    val stayState by stayViewModel.uiState.collectAsState()
    val trip = uiState.trip
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val mediaScope = rememberCoroutineScope()
    LaunchedEffect(uiState.error) { uiState.error?.let { snackbarHostState.showSnackbar(it) } }

    // Permission check (Observing state reactively)
    val canEdit = remember(uiState.currentUserMember) {
        val role = uiState.currentUserMember?.role
        role == com.example.travelmate.domain.model.TripMember.ROLE_OWNER || 
        role == com.example.travelmate.domain.model.TripMember.ROLE_EDITOR
    }
    val isOwner = remember(uiState.currentUserMember) {
        uiState.currentUserMember?.role == com.example.travelmate.domain.model.TripMember.ROLE_OWNER
    }
    
    // Check if trip was deleted or user was removed
    LaunchedEffect(uiState.error) {
        if (uiState.error?.contains("không thuộc nhóm", ignoreCase = true) == true || 
            uiState.error?.contains("Không tìm thấy", ignoreCase = true) == true) {
            onBackClick()
        }
    }

    LaunchedEffect(tripId) {
        viewModel.getTrip(tripId)
        stayViewModel.observe(tripId)
    }

    var editStayId by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    var removeStayId by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    stayState.stays.find { it.id == editStayId }?.let { stay ->
        SavedStayDialog(stay, uiState.trip, stayState.stays, canEdit, stayState.isSaving, stayState.error,
            onDismiss = { editStayId = null }, onSave = { stayViewModel.update(it) { editStayId = null } })
    }
    stayState.stays.find { it.id == removeStayId }?.let { stay ->
        StayAlertDialog(StayAlert.REMOVE, onDismiss = { removeStayId = null }, onConfirm = {
            removeStayId = null; stayViewModel.delete(tripId, stay.id)
        })
    }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteActivityId by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    var deleteActivityDay by rememberSaveable(tripId) { mutableIntStateOf(0) }
    var deleteExpenseId by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    if (deleteActivityId != null || deleteExpenseId != null) {
        AlertDialog(onDismissRequest = { deleteActivityId = null; deleteExpenseId = null },
            title = { Text(if (deleteActivityId != null) "Xóa hoạt động?" else "Xóa khoản chi?") },
            text = { Text("Thao tác này không thể hoàn tác.") },
            confirmButton = { TextButton(onClick = {
                deleteActivityId?.let { viewModel.deleteActivity(deleteActivityDay, it) }
                deleteExpenseId?.let(viewModel::deleteExpense)
                deleteActivityId = null; deleteExpenseId = null
            }) { Text("Xóa", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteActivityId = null; deleteExpenseId = null }) { Text("Hủy") } })
    }
    var selectedTab by androidx.compose.runtime.saveable.rememberSaveable(tripId) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var pendingMap by androidx.compose.runtime.saveable.rememberSaveable(tripId) { mutableStateOf(initialMap) }
    val tabStates = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val tabs = listOf("Tổng quan", "Lịch trình", "Lưu trú", "Chi tiêu", "Ảnh")

    // State to trigger Add/Edit Activity dialog
    var showActivityDialog by rememberSaveable(tripId) { mutableStateOf(false) }
    var editingActivityId by rememberSaveable(tripId) { mutableStateOf<String?>(null) }
    var selectedDayIndexForActivity by rememberSaveable(tripId) { mutableIntStateOf(0) }
    val editingActivity = trip?.itinerary?.getOrNull(selectedDayIndexForActivity)?.activities?.firstOrNull { it.id == editingActivityId }
    
    var selectedImageUrl by remember { mutableStateOf<String?>(null) }

    if (showDeleteDialog) {
        DeleteTripConfirmDialog(
            tripName = trip?.name ?: "chuyến đi này",
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                viewModel.deleteTrip(tripId, onDeleteTripSuccess)
                showDeleteDialog = false
            }
        )
    }

    if (showActivityDialog && trip != null && (editingActivityId == null || editingActivity != null)) {
        val currentDayActivities = trip?.itinerary?.getOrNull(selectedDayIndexForActivity)?.activities ?: emptyList()
        ActivityDialog(
            tripContext = trip,
            dayInfo = trip?.itinerary?.getOrNull(selectedDayIndexForActivity)?.let { "Day ${it.dayNumber}" } ?: "",
            activity = editingActivity,
            existingActivities = currentDayActivities,
            canEdit = canEdit,
            onDismiss = { 
                showActivityDialog = false
                editingActivityId = null
            },
            onConfirm = { act, imageBytes ->
                viewModel.saveActivity(selectedDayIndexForActivity, act, imageBytes)
                showActivityDialog = false
                editingActivityId = null
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Header Image
            Box(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                AsyncImage(
                    model = trip?.coverImageUrl.takeIf { it?.isNotEmpty() == true } ?: "https://images.unsplash.com/photo-1583417319070-4a69db38a482",
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
                
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onBackClick, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.2f))) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val context = LocalContext.current
                        val coverPicker = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.PickVisualMedia(),
                            onResult = { uri ->
                                uri?.let { image ->
                                    mediaScope.launch {
                                        val bytes = ImageCompressor.compressImageUri(context, image)
                                        if (bytes != null) viewModel.updateTripCover(bytes)
                                        else snackbarHostState.showSnackbar("Không đọc được ảnh. Vui lòng chọn lại ảnh.")
                                    }
                                }
                            }
                        )

                        if (canEdit) {
                            HeaderIcon(icon = Icons.Default.AddPhotoAlternate, label = "Đổi ảnh bìa", onClick = {
                                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                        }

                        HeaderIcon(icon = Icons.Default.History, label = "Lịch sử chuyến đi", onClick = onHistoryClick)
                        HeaderIcon(icon = Icons.Default.Share, label = "Chia sẻ chuyến đi", onClick = {
                            val shareText = "Hãy tham gia cùng tôi trong chuyến đi: ${trip?.name}\n" +
                                    "Mã mời: ${trip?.inviteCode}\n" +
                                    "Hoặc dùng link: travelmate://join?token=${trip?.shareToken}\n\n" +
                                    "Chia sẻ từ TravelMate"
                            
                            val sendIntent: Intent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, null)
                            context.startActivity(shareIntent)
                        })
                        HeaderIcon(icon = Icons.Default.Group, label = "Thành viên chuyến đi", onClick = onManageMembersClick)
                        if (canEdit) {
                            HeaderIcon(icon = Icons.Default.Edit, label = "Sửa chuyến đi", onClick = onEditClick)
                        }
                        if (isOwner) {
                            HeaderIcon(icon = Icons.Default.Delete, label = "Xóa chuyến đi", onClick = {
                                showDeleteDialog = true
                            })
                        }
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = GreenPrimary, shape = RoundedCornerShape(8.dp)) {
                            val statusText = when(trip?.getCalculatedStatus()?.uppercase()) {
                                "UPCOMING" -> "SẮP TỚI"
                                "ONGOING" -> "ĐANG ĐI"
                                "COMPLETED" -> "HOÀN THÀNH"
                                "CANCELLED" -> "ĐÃ HỦY"
                                else -> trip?.status?.uppercase() ?: "SẮP TỚI"
                            }
                            Text(text = statusText, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                        uiState.currentUserMember?.let { member ->
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = when(member.role) {
                                    com.example.travelmate.domain.model.TripMember.ROLE_OWNER -> Color(0xFFFFD700) // Gold
                                    com.example.travelmate.domain.model.TripMember.ROLE_EDITOR -> BluePrimary
                                    else -> GrayText
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = member.role,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(text = trip?.name ?: "Loading...", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                        Text(text = " ${trip?.destination ?: ""} • ${trip?.durationDays ?: 0} ngày", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }
            }

            // Tabs
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = BluePrimary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = BluePrimary,
                        height = 3.dp
                    )
                }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(text = title, fontSize = 14.sp, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            // Content
            Box(modifier = Modifier.fillMaxSize()) {
                if (uiState.isLoading && trip == null) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = BluePrimary)
                } else if (trip == null && uiState.error != null) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(uiState.error.orEmpty(), textAlign = TextAlign.Center)
                        Button(onClick = { viewModel.getTrip(tripId, forceRefresh = true) }) { Text("Thử lại") }
                    }
                } else {
                    tabStates.SaveableStateProvider(selectedTab) {
                        when (selectedTab) {
                            0 -> OverviewTab(
                                trip = trip,
                                totalSpent = uiState.totalSpent,
                                expenses = uiState.expenses,
                                members = uiState.members,
                                currentUserMember = uiState.currentUserMember,
                                canEdit = canEdit,
                                onAddExpense = { selectedTab = 3 },
                                onFindStay = onFindStayClick,
                                onViewWeather = { uiState.trip?.destinationId?.takeIf { it.isNotBlank() }?.let(onViewDestination) },
                                stays = stayState.stays,
                                onAddActivity = {
                                    selectedDayIndexForActivity = 0
                                    showActivityDialog = true
                                }
                            )
                            1 -> {
                                ItineraryTab(
                                    itinerary = trip?.itinerary ?: emptyList(),
                                    initialDay = initialDay,
                                    initialMap = pendingMap,
                                    onInitialMapConsumed = { pendingMap = false },
                                    canEdit = canEdit,
                                    onAddActivityClick = { dayIndex ->
                                        selectedDayIndexForActivity = dayIndex
                                        editingActivityId = null
                                        showActivityDialog = true
                                    },
                                    onEditActivityClick = { dayIndex, activity ->
                                        selectedDayIndexForActivity = dayIndex
                                        editingActivityId = activity.id
                                        showActivityDialog = true
                                    },
                                    onToggleDone = { day, id -> viewModel.toggleActivityDone(day, id) },
                                    onDeleteActivity = { day, id -> deleteActivityDay = day; deleteActivityId = id },
                                    trip = trip
                                )
                            }
                            2 -> StayTab(
                                stays = stayState.stays,
                                isLoading = stayState.isLoading,
                                error = stayState.error,
                                onFindPlaceClick = onFindStayClick,
                                onRefresh = { stayViewModel.observe(tripId, force = true) },
                                onRemoveStay = { stay -> removeStayId = stay.id },
                                onOpenStay = { stay -> editStayId = stay.id }, canEdit = canEdit
                            )
                            3 -> TripExpensesTab(
                                trip = trip,
                                totalSpent = uiState.totalSpent,
                                expenses = uiState.expenses,
                                canEdit = canEdit,
                                onAddClick = { onAddExpenseClick() },
                                onEditExpense = onEditExpenseClick,
                                onDeleteExpense = { id -> deleteExpenseId = id }
                            )
                            4 -> PhotoLibraryScreen(tripId = tripId, embedded = true,
                                onOpenLibrary = onPhotoLibraryClick,
                                onOpenTrip = { })
                        }
                    }
                }
            }
        }
    }

    selectedImageUrl?.let { url ->
        ImageViewerDialog(imageUrl = url, onDismiss = { selectedImageUrl = null })
    }
}

@Composable
private fun HeaderIcon(icon: ImageVector, onClick: () -> Unit = {}, label: String? = null) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.3f))) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}
