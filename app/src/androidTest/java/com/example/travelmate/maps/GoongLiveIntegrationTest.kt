package com.example.travelmate.maps

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.MainActivity
import com.example.travelmate.data.remote.goong.*
import com.example.travelmate.data.repository.GoongPlaceRepository
import com.example.travelmate.data.repository.GoongRoutingRepository
import com.example.travelmate.di.GoongModule
import com.example.travelmate.di.NetworkModule
import com.example.travelmate.domain.model.GeoPoint
import com.example.travelmate.ui.components.GoongMap
import com.example.travelmate.ui.components.MapPin
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit opt-in only: this suite consumes real Goong requests/map loads, never runs by default. */
@RunWith(AndroidJUnit4::class)
class GoongLiveIntegrationTest {
    private fun requireOptIn() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("goongLive") == "true")
        assertTrue("Live checks require both configured keys", GoongConfig().restAvailable && GoongConfig().mapAvailable)
    }

    @Test fun restClientMapsRealResponsesAndReusesCache() = runBlocking {
        requireOptIn()
        val config = GoongConfig()
        val usage = GoongUsage()
        val client = GoongModule.provideClient(GoongRequestInterceptor(config, usage))
        val retrofit = GoongModule.provideRetrofit(client, NetworkModule.provideJson())
        val api = GoongModule.provideApi(retrofit)
        val store = GoongRequestStore()
        val places = GoongPlaceRepository(api, config, store)
        val routing = GoongRoutingRepository(api, config, store)
        val predictions = places.autocomplete("Ho Hoan Kiem Ha Noi")
        assertTrue(predictions.isNotEmpty())
        val detail = places.detail(predictions.first().id)
        assertTrue(detail.latitude in 20.0..22.0)
        assertTrue(detail.longitude in 104.0..107.0)
        places.autocomplete("Ho Hoan Kiem Ha Noi")
        places.detail(predictions.first().id)
        assertEquals(1, usage.snapshot()["/v2/place/autocomplete"])
        assertEquals(1, usage.snapshot()["/v2/place/detail"])
        assertEquals(predictions.first().id, places.locate(predictions.first().id).id)
        val origin = GeoPoint(21.0287, 105.8524)
        val destination = GeoPoint(21.0368, 105.8347)
        assertTrue(places.forward("Ho Hoan Kiem, Ha Noi").isNotEmpty())
        assertTrue(places.reverse(origin).isNotEmpty())
        val route = routing.direction(origin, destination)
        assertTrue(route.estimate.meters > 0)
        assertTrue(route.encodedPolyline.isNotBlank())
        assertEquals(2, routing.matrix(origin, listOf(destination, GeoPoint(21.0301, 105.8354))).size)
        assertEquals(3, routing.optimize(listOf(origin, GeoPoint(21.0300, 105.8500), destination)).originalIndices.size)
        assertTrue(routing.staticRoute(origin, destination).isNotEmpty())
    }

    @Test fun nativeMapLoadsAndRecreatesWithoutAuthentication() {
        requireOptIn()
        val pins = listOf(MapPin("lake", "Ho Hoan Kiem", GeoPoint(21.0287, 105.8524)))
        val loaded = CountDownLatch(1)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { MaterialTheme { GoongMap(pins, Modifier.fillMaxSize(), onLoaded = { loaded.countDown() }) } }
            }
            assertTrue("Native map style did not load", loaded.await(60, TimeUnit.SECONDS))
            scenario.recreate()
            val reloaded = CountDownLatch(1)
            scenario.onActivity { activity ->
                activity.setContent { MaterialTheme { GoongMap(pins, Modifier.fillMaxSize(), onLoaded = { reloaded.countDown() }) } }
            }
            assertTrue("Native map style did not load after recreation", reloaded.await(60, TimeUnit.SECONDS))
            android.os.SystemClock.sleep(1500)
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val screenshot = instrumentation.uiAutomation.takeScreenshot()
            if (screenshot != null) {
                val output = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "goong-map-live.png")
                output.outputStream().use { screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                screenshot.recycle()
            }
        }
    }
}
