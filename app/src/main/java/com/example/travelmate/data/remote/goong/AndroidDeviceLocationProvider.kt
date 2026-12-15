package com.example.travelmate.data.remote.goong

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.travelmate.domain.model.GeoPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/** Reads Android location only on an explicit action. This is not the paid Goong Geolocation API. */
class AndroidDeviceLocationProvider @Inject constructor(@param:ApplicationContext private val context: Context) : com.example.travelmate.domain.repository.DeviceLocationProvider {
    @Suppress("DEPRECATION", "MissingPermission")
    override suspend fun current(): GeoPoint = withTimeout(20_000) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        check(fine || coarse) { "Cần cấp quyền vị trí để dùng vị trí hiện tại." }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = when {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> error("Hãy bật dịch vụ vị trí hoặc chọn điểm xuất phát trên bản đồ.")
        }
        val location = suspendCancellableCoroutine<Location> { continuation ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    manager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(location)
                }
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
            if (continuation.isActive) manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            if (!continuation.isActive) manager.removeUpdates(listener)
        }
        GeoPoint(location.latitude, location.longitude)
    }
}
