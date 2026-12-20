package com.example.travelmate.domain.model

enum class HotelFailure { NETWORK, CONFIGURATION, AUTHORIZATION, LIMIT, PROVIDER, INVALID_RESPONSE }
class HotelServiceException(val reason: HotelFailure, val requestId: String? = null, cause: Throwable? = null) : RuntimeException(
    when (reason) {
        HotelFailure.NETWORK -> "Không kết nối được dịch vụ chỗ ở. Kiểm tra mạng và địa chỉ dịch vụ."
        HotelFailure.CONFIGURATION -> "Dịch vụ chỗ ở chưa sẵn sàng. Cần kiểm tra cấu hình backend."
        HotelFailure.AUTHORIZATION -> "Dịch vụ chỗ ở chưa được cấp quyền truy cập."
        HotelFailure.LIMIT -> "Dịch vụ chỗ ở đạt giới hạn truy vấn. Vui lòng thử lại sau."
        HotelFailure.PROVIDER -> "Nhà cung cấp chỗ ở đang gặp lỗi. Vui lòng thử lại."
        HotelFailure.INVALID_RESPONSE -> "Không đọc được dữ liệu chỗ ở. Vui lòng thử lại."
    }, cause
)
