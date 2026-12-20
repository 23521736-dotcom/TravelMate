package com.example.travelmate.home

import androidx.activity.compose.setContent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.ui.theme.TravelMateTheme
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.travelmate.MainActivity
import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.screen.HomeActions
import com.example.travelmate.ui.screen.HomeContent
import com.example.travelmate.ui.viewmodel.HomeUiState
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Deterministic content tests: no live Goong, Nuitee or Firestore data. */
class HomeUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun show(state: HomeUiState, actions: HomeActions = HomeActions()) {
        rule.runOnUiThread { rule.activity.setContent {
            TravelMateTheme { Scaffold { padding -> Box(Modifier.padding(padding)) { HomeContent(state, actions) } } }
        } }
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(instrumentation.targetContext.getExternalFilesDir(null), name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    @Test fun emptyAccountCanCreateTripAndOpenSearch() {
        var create = false
        var search = false
        show(HomeUiState(tripsLoaded = true, destinationsLoading = false), HomeActions(createTrip = { create = true }, search = { search = true }))
        rule.onNodeWithText("Tìm điểm đến").performClick()
        rule.onNodeWithText("Sẵn sàng cho chuyến đi tiếp theo?").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Tạo chuyến đi")[0].performScrollTo().performClick()
        rule.runOnIdle { assertTrue(create); assertTrue(search) }
    }

    @Test fun shortcutsKeepSelectedTripAndMapContext() {
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trip = Trip(id = "selected", name = "Đi Hà Nội", startDate = start, endDate = start + 86_400_000)
        var selected: String? = null
        var section = -1
        var map = false
        show(HomeUiState(trips = listOf(trip), selectedTrip = trip, tripsLoaded = true, destinationsLoading = false),
            HomeActions(openSection = { id, tab, _, openMap -> selected = id; section = tab; map = openMap }))
        screenshot("home-active.png")
        rule.onNodeWithText("Bản đồ").performScrollTo().performClick()
        rule.runOnIdle { assertEquals("selected", selected); assertEquals(1, section); assertTrue(map) }
        rule.onNodeWithText("Chỗ ở").performClick()
        rule.runOnIdle { assertEquals("selected", selected); assertEquals(2, section); assertFalse(map) }
    }

    @Test fun failedTripLoadIsNotPresentedAsNewUser() {
        var retry = false
        show(HomeUiState(tripsLoaded = true, tripError = "Unavailable", destinationsLoading = false), HomeActions(refresh = { retry = true }))
        rule.onNodeWithText("Sẵn sàng cho chuyến đi tiếp theo?").assertDoesNotExist()
        rule.onNodeWithText("Thử lại").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(retry) }
    }

    @Test fun mixedCurrenciesDoNotProduceMisleadingRemainingBudget() {
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trip = Trip(id = "money", name = "Ngân sách", startDate = start, endDate = start + 86_400_000, budgetAmount = 2_000_000.0)
        show(HomeUiState(trips = listOf(trip), selectedTrip = trip, tripsLoaded = true,
            expensesLoaded = true, staysLoaded = true, destinationsLoading = false,
            expenses = listOf(Expense(amount = 50_000.0), Expense(amount = 10.0, currency = "USD"))))
        val explanation = "Các loại tiền được hiển thị riêng, chưa quy đổi để tính ngân sách còn lại."
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(explanation))
        rule.onNodeWithText(explanation).assertIsDisplayed()
        rule.onNodeWithText("Đã chi: 50.000 VND").assertExists()
        rule.onNodeWithText("Đã chi: 10 USD").assertExists()
        rule.onNodeWithText("Thêm khoản chi").assertDoesNotExist()
        rule.onNodeWithText("Còn lại:", substring = true).assertDoesNotExist()
        screenshot("home-budget.png")
    }

    @Test fun allFeaturesRemainVisibleWithoutAnyTripAndExplainHowToStart() {
        var create = false
        show(HomeUiState(tripsLoaded = true, destinationsLoading = false), HomeActions(createTrip = { create = true }))
        listOf("Lịch trình", "Bản đồ", "Chỗ ở", "Chi tiêu").forEach { title ->
            rule.onNodeWithText(title).assertIsDisplayed()
        }
        screenshot("home-empty-features.png")
        rule.onNodeWithText("Chỗ ở").performClick()
        rule.onNodeWithText("Bạn chưa có chuyến đi.", substring = true).assertIsDisplayed()
        rule.onNode(hasText("Tạo chuyến đi") and hasAnyAncestor(isDialog())).performClick()
        rule.runOnIdle { assertTrue(create) }
    }

    @Test fun completedTripKeepsItineraryStaysAndExpensesAvailable() {
        val start = LocalDate.now().minusDays(5).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trip = Trip(id = "past", name = "Chuyến đã đi", startDate = start, endDate = start + 86_400_000,
            itinerary = listOf(ItineraryDay(activities = listOf(TripActivity(id = "activity", title = "Tham quan Văn Miếu", time = "09:00")))))
        show(HomeUiState(trips = listOf(trip), selectedTrip = trip, tripsLoaded = true, destinationsLoading = false,
            staysLoaded = true, expensesLoaded = true, stays = listOf(Stay(placeName = "Khách sạn đã lưu")),
            expenses = listOf(Expense(amount = 250_000.0))))
        rule.onNodeWithText("ĐÃ KẾT THÚC").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("SẮP KHỞI HÀNH").assertDoesNotExist()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Tham quan Văn Miếu", substring = true))
        rule.onNodeWithText("Lịch trình đã lưu").assertExists()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Khách sạn đã lưu"))
        rule.onNodeWithText("Chỗ ở đã lưu").assertExists()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Đã chi: 250.000 VND"))
        rule.onNodeWithText("Đã chi: 250.000 VND").assertIsDisplayed()
    }

    @Test fun choosingCompletedTripFromFeaturePickerPreservesRequestedSection() {
        val start = LocalDate.now().minusDays(5).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trip = Trip(id = "past", name = "Chuyến cũ của tôi", startDate = start, endDate = start + 86_400_000)
        var chosen: String? = null
        var opened: String? = null
        var tab = -1
        show(HomeUiState(trips = listOf(trip), tripsLoaded = true, destinationsLoading = false),
            HomeActions(selectTrip = { chosen = it }, openSection = { id, section, day, map ->
                opened = id; tab = section; assertEquals(0, day); assertFalse(map)
            }))
        rule.onNodeWithText("Chỗ ở").performClick()
        rule.onNodeWithText("Chuyến cũ của tôi").performClick()
        rule.runOnIdle { assertEquals("past", chosen); assertEquals("past", opened); assertEquals(2, tab) }
    }
}
