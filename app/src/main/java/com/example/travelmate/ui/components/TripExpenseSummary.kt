package com.example.travelmate.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelmate.domain.model.*
import kotlin.math.abs

const val MIXED_CURRENCY_NOTE = "Các loại tiền được hiển thị riêng, chưa quy đổi để tính ngân sách còn lại."

@Composable
fun TripBudgetContent(trip: Trip?, expenses: List<Expense>) {
    val summary = remember(trip, expenses) { tripBudgetSummary(trip, expenses) }
    Text("Tổng quan ngân sách", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    if (summary.totals.isEmpty()) Text("Đã chi: ${moneyText(0.0, summary.currency)}")
    summary.totals.forEach { (currency, amount) ->
        Text("Đã chi: ${moneyText(amount, currency)}", style = MaterialTheme.typography.titleLarge)
    }
    if (summary.budget > 0 && summary.budget.isFinite()) {
        Text("Ngân sách: ${moneyText(summary.budget, summary.currency)}")
        summary.remaining?.let { remaining ->
            Text(
                if (remaining >= 0) "Còn lại: ${moneyText(remaining, summary.currency)}" else "Vượt ngân sách: ${moneyText(abs(remaining), summary.currency)}",
                color = if (remaining >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        summary.progress?.let { progress ->
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape))
        }
    } else Text("Chưa thiết lập ngân sách.", style = MaterialTheme.typography.bodySmall)
    if (!summary.comparable && summary.totals.isNotEmpty()) {
        Text(
            if (summary.totals.keys.any { it != summary.currency }) MIXED_CURRENCY_NOTE else "Chưa thể tính ngân sách. Kiểm tra lại dữ liệu khoản chi.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** The same currency selector feeds the chart and its legend; currencies are never added together. */
@Composable
fun ExpenseCategoryBreakdown(expenses: List<Expense>, budgetCurrency: String, donut: Boolean) {
    val currencies = remember(expenses) { expenseTotals(expenses).keys.sorted() }
    var chosenCurrency by rememberSaveable(budgetCurrency) { mutableStateOf(budgetCurrency.trim().uppercase()) }
    val currency = chosenCurrency.takeIf { it in currencies } ?: currencies.firstOrNull()
    if (currency == null) {
        Text("Chưa có chi tiêu.", style = MaterialTheme.typography.bodySmall)
        return
    }
    if (currencies.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        currencies.forEach { value -> FilterChip(value == currency, { chosenCurrency = value }, label = { Text(value) }) }
    }
    Text("Đơn vị: $currency", style = MaterialTheme.typography.bodySmall)
    val categories = remember(expenses, currency) {
        expenses.filter { it.currency.trim().uppercase() == currency && it.amount.isFinite() }
            .groupBy { it.category }.mapValues { (_, rows) -> rows.sumOf { it.amount }.coerceAtLeast(0.0) }
            .entries.sortedByDescending { it.value }
    }
    val total = categories.sumOf { it.value }
    if (!total.isFinite() || total <= 0) {
        Text("Chưa có khoản chi dương hợp lệ để vẽ biểu đồ.", style = MaterialTheme.typography.bodySmall)
        return
    }
    val colors = listOf(Color(0xFFFF9800), Color(0xFF2196F3), Color(0xFF7E57C2), Color(0xFF26A69A), Color(0xFFEF5350))
    Spacer(Modifier.height(12.dp))
    if (donut) Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(100.dp)) {
            var start = -90f
            categories.forEachIndexed { index, entry ->
                val sweep = (entry.value / total * 360).toFloat()
                drawArc(colors[index % colors.size], start, sweep, false, style = Stroke(width = 16.dp.toPx()))
                start += sweep
            }
        }
        Column(Modifier.weight(1f).padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEachIndexed { index, entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.size(8.dp), shape = CircleShape, color = colors[index % colors.size]) {}
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(entry.key, style = MaterialTheme.typography.bodySmall)
                        Text(moneyText(entry.value, currency), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    } else Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom
    ) {
        categories.forEachIndexed { index, entry ->
            val fraction = (entry.value / total).toFloat()
            Column(Modifier.width(78.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                Surface(Modifier.width(30.dp).height((fraction * 85).coerceAtLeast(4f).dp), color = colors[index % colors.size], shape = MaterialTheme.shapes.small) {}
                Text(entry.key, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
