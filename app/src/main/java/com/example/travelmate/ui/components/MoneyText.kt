package com.example.travelmate.ui.components

import java.text.NumberFormat
import java.util.Locale

fun moneyText(amount: Double, currency: String): String {
    if (!amount.isFinite()) return "Số tiền không hợp lệ"
    val formatted = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(amount)
    return "$formatted ${currency.trim().uppercase().ifBlank { "Chưa rõ tiền tệ" }}"
}
