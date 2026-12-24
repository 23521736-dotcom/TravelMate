package com.example.travelmate.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.components.*
import com.example.travelmate.ui.viewmodel.ExpenseViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseScreen(
    onAddExpenseClick: () -> Unit,
    onExpenseClick: (String, String?) -> Unit = { _, _ -> },
    onBackClick: (() -> Unit)? = null,
    viewModel: ExpenseViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showBudget by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    var currency by rememberSaveable { mutableStateOf("Tất cả") }
    var category by rememberSaveable { mutableStateOf("Tất cả") }
    var query by rememberSaveable { mutableStateOf("") }
    var tripFilter by rememberSaveable { mutableStateOf("all") }
    var pageSize by rememberSaveable(state.month, currency, category, query, tripFilter) { mutableIntStateOf(50) }
    val rows = state.currentMonthExpenses.filter { (currency == "Tất cả" || it.currency == currency) &&
        (tripFilter == "all" || if (tripFilter == "personal") it.tripId.isBlank() || it.tripId == "global" else it.tripId == tripFilter) &&
        (category == "Tất cả" || it.category == category) && (query.isBlank() || it.description.contains(query, true)) }
    LaunchedEffect(state.budgetSaved) { if (state.budgetSaved > 0) showBudget = false }
    if (showBudget) {
        var amount by rememberSaveable { mutableStateOf(state.monthlyBudget?.amount?.toString().orEmpty()) }
        var threshold by rememberSaveable { mutableStateOf((state.monthlyBudget?.thresholdPercent ?: 80).toString()) }
        var unit by rememberSaveable { mutableStateOf(state.monthlyBudget?.currency ?: "VND") }
        AlertDialog(onDismissRequest = { if (!state.isSavingBudget) showBudget = false }, title = { Text("Ngân sách tháng ${state.month}") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it }, label = { Text("Ngân sách") }, singleLine = true)
                OutlinedTextField(unit, { unit = it.trim().uppercase().take(3) }, label = { Text("Đơn vị tiền, ví dụ VND") }, singleLine = true)
                OutlinedTextField(threshold, { threshold = it }, label = { Text("Cảnh báo từ (%)") }, singleLine = true)
                Text("Chưa quy đổi ngoại tệ. Vượt ngân sách vẫn ghi nhận được khoản chi.", style = MaterialTheme.typography.bodySmall)
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } }, confirmButton = { TextButton(enabled = !state.isSavingBudget, onClick = {
                viewModel.saveBudget(amount.replace(',', '.').toDoubleOrNull() ?: Double.NaN, threshold.toIntOrNull() ?: 0, unit)
            }) { Text(if (state.isSavingBudget) "Đang lưu…" else "Lưu") } },
            dismissButton = { TextButton(enabled = !state.isSavingBudget, onClick = { showBudget = false; viewModel.clearError() }) { Text("Hủy") } })
    }
    Scaffold(topBar = { TopAppBar(title = { Text("Chi tiêu", fontWeight = FontWeight.Bold) },
        navigationIcon = { if (onBackClick != null) IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") } },
        actions = {
            IconButton(onClick = viewModel::refreshData) { Icon(Icons.Default.Refresh, "Tải lại chi tiêu") }
            IconButton(onClick = { viewModel.clearError(); showBudget = true }) { Icon(Icons.Default.AccountBalanceWallet, "Ngân sách tháng") }
        }) }, floatingActionButton = { FloatingActionButton(onClick = onAddExpenseClick) { Icon(Icons.Default.Add, "Thêm chi tiêu") } }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = { viewModel.changeMonth(-1) }) { Icon(Icons.Default.ChevronLeft, "Tháng trước") }
                Text("Tháng ${state.month}", fontWeight = FontWeight.Bold)
                IconButton(onClick = { viewModel.changeMonth(1) }) { Icon(Icons.Default.ChevronRight, "Tháng sau") }
            } }
            item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ngân sách tháng", style = MaterialTheme.typography.titleMedium)
                val summary = state.monthlySummary
                if (summary.totals.isEmpty()) Text("Chưa có chi tiêu trong tháng này.")
                summary.totals.forEach { (unit, value) -> Text("Đã chi: ${moneyText(value, unit)}") }
                state.monthlyBudget?.let { budget ->
                    Text("Ngân sách: ${moneyText(budget.amount, budget.currency)}")
                    summary.remaining?.let { Text(if (it >= 0) "Còn lại: ${moneyText(it, budget.currency)}" else "Vượt ngân sách: ${moneyText(-it, budget.currency)}") }
                    summary.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
                    if (!summary.comparable) Text(MIXED_CURRENCY_NOTE, style = MaterialTheme.typography.bodySmall)
                } ?: TextButton(onClick = { showBudget = true }) { Text("Thiết lập ngân sách") }
            } } }
            if (state.error != null && !showBudget) item { Column { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error); TextButton(onClick = viewModel::refreshData) { Text("Thử lại") } } }
            if (state.isLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.currentMonthExpenses.isNotEmpty()) item { Card { Column(Modifier.padding(16.dp)) {
                Text("Chi tiêu theo hạng mục", fontWeight = FontWeight.Bold)
                ExpenseCategoryBreakdown(state.currentMonthExpenses, state.monthlyBudget?.currency ?: "VND", donut = true)
            } } }
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (all) "Tất cả giao dịch trong tháng" else "Giao dịch gần đây", fontWeight = FontWeight.Bold)
                TextButton(onClick = { all = !all }) { Text(if (all) "Thu gọn" else "Xem tất cả") }
            } }
            if (all) {
                item { OutlinedTextField(query, { query = it }, label = { Text("Tìm nội dung giao dịch") }, modifier = Modifier.fillMaxWidth()) }
                item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val trips = state.currentMonthExpenses.map { it.tripId }.filter { it.isNotBlank() && it != "global" }.distinct()
                    (listOf("all" to "Mọi chuyến / cá nhân", "personal" to "Cá nhân") + trips.map { it to (state.tripNames[it] ?: "Chuyến ${it.take(8)}") }).forEach { (id, label) ->
                        FilterChip(tripFilter == id, { tripFilter = id }, label = { Text(label) })
                    }
                } }
                item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("Tất cả") + state.currentMonthExpenses.map { it.currency }.distinct()).forEach { value ->
                        FilterChip(currency == value, { currency = value }, label = { Text(value) })
                    }
                } }
                item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("Tất cả") + state.currentMonthExpenses.map { it.category }.distinct()).forEach { value ->
                        FilterChip(category == value, { category = value }, label = { Text(value) })
                    }
                } }
            }
            val visible = if (all) rows.take(pageSize) else state.currentMonthExpenses.take(10)
            if (visible.isEmpty() && !state.isLoading) item { Text(if (all) "Không có giao dịch phù hợp bộ lọc." else "Chưa có giao dịch trong tháng này.") }
            items(visible, key = Expense::id) { expense ->
                ElevatedCard(Modifier.fillMaxWidth().clickable { onExpenseClick(expense.id, expense.tripId.takeUnless { it.isBlank() || it == "global" }) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(expense.description.ifBlank { expense.category }, fontWeight = FontWeight.SemiBold)
                        Text(moneyText(expense.amount, expense.currency), style = MaterialTheme.typography.titleMedium)
                        Text("${expense.category} • ${SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(expense.date))}", style = MaterialTheme.typography.bodySmall)
                        Text(if (expense.tripId.isBlank() || expense.tripId == "global") "Chi tiêu cá nhân" else "Chi tiêu trong chuyến", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (all && rows.size > pageSize) item { TextButton(onClick = { pageSize += 50 }, modifier = Modifier.fillMaxWidth()) { Text("Xem thêm giao dịch (${visible.size}/${rows.size})") } }
        }
    }
}
