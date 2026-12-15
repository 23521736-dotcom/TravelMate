package com.example.travelmate.domain.model

enum class MapFailureReason { NETWORK, ACCESS_DENIED, QUOTA, SERVICE_UNAVAILABLE, INVALID_RESPONSE }

/** Domain error; callers do not need Retrofit or a provider response type. */
class MapServiceException(val reason: MapFailureReason, cause: Throwable? = null) : RuntimeException(
    when (reason) {
        MapFailureReason.NETWORK -> "Không kết nối được dịch vụ bản đồ. Kiểm tra mạng và thử lại."
        MapFailureReason.ACCESS_DENIED -> "Dịch vụ bản đồ chưa được cấp quyền truy cập. Vui lòng thử lại sau."
        MapFailureReason.QUOTA -> "Dịch vụ bản đồ đã đạt giới hạn truy vấn. Vui lòng thử lại sau."
        MapFailureReason.SERVICE_UNAVAILABLE -> "Dịch vụ bản đồ đang gián đoạn. Vui lòng thử lại sau."
        MapFailureReason.INVALID_RESPONSE -> "Dịch vụ trả về dữ liệu bản đồ không hợp lệ. Vui lòng thử lại."
    }, cause
)
