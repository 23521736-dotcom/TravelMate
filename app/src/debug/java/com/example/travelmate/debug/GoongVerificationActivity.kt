package com.example.travelmate.debug

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.travelmate.data.remote.goong.*
import com.example.travelmate.data.repository.GoongPlaceRepository
import com.example.travelmate.data.repository.GoongRoutingRepository
import com.example.travelmate.di.GoongModule
import com.example.travelmate.di.NetworkModule
import com.example.travelmate.domain.model.GeoPoint
import com.example.travelmate.ui.components.GoongMap
import com.example.travelmate.ui.components.MapPin
import com.example.travelmate.ui.theme.TravelMateTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Opt-in diagnostic host. This activity and its manifest entry never enter release APKs. */
class GoongVerificationActivity : ComponentActivity() {
    private var result by mutableStateOf("Chưa chạy kiểm tra REST")
    private var running by mutableStateOf(false)
    private var mapReady by mutableStateOf(false)
    private val origin = GeoPoint(21.0287, 105.8524)
    private val destination = GeoPoint(21.0368, 105.8347)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TravelMateTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        Text("Kiểm tra Goong — bản debug", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                        Text(result, modifier = Modifier.padding(horizontal = 16.dp))
                        Text(if (mapReady) "Đã tải style bản đồ" else "Đang chờ bản đồ", modifier = Modifier.padding(horizontal = 16.dp))
                        Button(onClick = { runChecks() }, enabled = !running, modifier = Modifier.padding(16.dp)) { Text("Chạy kiểm tra REST (dùng quota thật)") }
                        GoongMap(listOf(MapPin("origin", "Hồ Hoàn Kiếm", origin), MapPin("destination", "Điểm đến", destination)),
                            Modifier.fillMaxWidth().weight(1f), onLoaded = {
                                mapReady = true
                                Log.i(TAG, "map_style_loaded=true")
                            })
                    }
                }
            }
        }
        if (intent.getBooleanExtra("runApi", false)) runChecks()
    }

    private fun runChecks() {
        if (running) return
        running = true
        lifecycleScope.launch {
            try {
                val config = GoongConfig()
                check(config.restAvailable) { "Thiếu cấu hình REST" }
                val usage = GoongUsage()
                val client = GoongModule.provideClient(GoongRequestInterceptor(config, usage))
                val api = GoongModule.provideApi(GoongModule.provideRetrofit(client, NetworkModule.provideJson()))
                val store = GoongRequestStore()
                val places = GoongPlaceRepository(api, config, store)
                val routing = GoongRoutingRepository(api, config, store)
                val predictions = places.autocomplete("Ho Hoan Kiem Ha Noi")
                check(predictions.isNotEmpty())
                delay(350)
                val detail = places.detail(predictions.first().id)
                check(detail.latitude in 20.0..22.0 && detail.longitude in 104.0..107.0)
                places.autocomplete("Ho Hoan Kiem Ha Noi")
                places.detail(predictions.first().id)
                check(usage.snapshot()["/v2/place/autocomplete"] == 1 && usage.snapshot()["/v2/place/detail"] == 1)
                delay(350)
                check(places.locate(predictions.first().id).id == predictions.first().id)
                delay(350)
                check(places.forward("Ho Hoan Kiem, Ha Noi").isNotEmpty())
                delay(350)
                check(places.reverse(origin).isNotEmpty())
                delay(350)
                check(routing.direction(origin, destination).estimate.meters > 0)
                delay(350)
                check(routing.matrix(origin, listOf(destination, GeoPoint(21.0301, 105.8354))).size == 2)
                delay(350)
                check(routing.optimize(listOf(origin, GeoPoint(21.0300, 105.8500), destination)).originalIndices.size == 3)
                delay(350)
                check(routing.staticRoute(origin, destination).isNotEmpty())
                result = "Đạt 9 kiểm tra REST; cache dùng lại dữ liệu đúng"
                Log.i(TAG, "rest_checks_passed=9;cache_verified=true")
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                result = "Chưa đạt kiểm tra: ${error.javaClass.simpleName}"
                Log.e(TAG, "rest_checks_failed=${error.javaClass.simpleName}")
            } finally { running = false }
        }
    }

    companion object { private const val TAG = "TravelMateGoongProbe" }
}
