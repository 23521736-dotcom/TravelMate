package com.example.travelmate.ui.viewmodel

import com.example.travelmate.domain.model.MapServiceException

internal fun mapErrorMessage(error: Exception): String = when (error) {
    is MapServiceException -> error.message ?: "Không kết nối được dịch vụ bản đồ."
    is IllegalArgumentException, is IllegalStateException -> error.message ?: "Thông tin địa điểm chưa hợp lệ."
    else -> "Không xử lý được yêu cầu bản đồ. Vui lòng thử lại."
}
