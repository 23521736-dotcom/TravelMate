package com.example.travelmate.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.travelmate.BuildConfig

data class MapFeatureAvailability(val enabled: Boolean, val hasRestKey: Boolean, val hasTilesKey: Boolean) {
    val routingReady: Boolean get() = enabled && hasRestKey
    val mapReady: Boolean get() = enabled && hasTilesKey
    companion object {
        fun current() = MapFeatureAvailability(BuildConfig.GOONG_ENABLED,
            BuildConfig.GOONG_REST_API_KEY.isNotBlank(), BuildConfig.GOONG_MAP_TILES_KEY.isNotBlank())
    }
}

@Composable
fun FeatureNotice(title: String, message: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun MapFeatureNotice(availability: MapFeatureAvailability = MapFeatureAvailability.current()) {
    when {
        !availability.enabled -> FeatureNotice("Bản đồ và đường đi chưa sẵn sàng", "Bạn vẫn có thể xem địa điểm và chỗ ở trong danh sách. Các công cụ bản đồ sẽ dùng được sau khi dịch vụ được kích hoạt.")
        !availability.mapReady && !availability.routingReady -> FeatureNotice("Dịch vụ bản đồ chưa sẵn sàng", "Bạn vẫn có thể xem danh sách và lưu chỗ ở. Vui lòng quay lại sau.")
        !availability.mapReady -> FeatureNotice("Chưa thể hiển thị bản đồ", "Bạn có thể nhập địa chỉ xuất phát để xem khoảng cách và thời gian. Phần hiển thị bản đồ đang chờ kích hoạt.")
        !availability.routingReady -> FeatureNotice("Đang ở chế độ xem bản đồ", "Bạn có thể xem vị trí. Tìm địa chỉ, tính đường đi và tối ưu lịch trình đang chờ kích hoạt.")
    }
}
