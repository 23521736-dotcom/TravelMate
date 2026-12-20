package com.example.travelmate.maps

import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.travelmate.MainActivity
import com.example.travelmate.domain.model.*
import com.example.travelmate.ui.components.ItineraryMapDialog
import org.junit.Rule
import org.junit.Test

/** No coordinates: these UI checks never load Goong resources or spend quota. */
class ItineraryMapUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun missingLocationsRemainVisibleAndDaysCanBeSwitched() {
        val trip = Trip(id = "ui-only", itinerary = listOf(
            ItineraryDay(dayNumber = 1, activities = listOf(TripActivity(id = "a", title = "Tham quan", note = "Mang nước"))),
            ItineraryDay(dayNumber = 2, activities = listOf(TripActivity(id = "b", title = "Ăn trưa", note = "Đặt bàn trước")))
        ))
        rule.runOnUiThread { rule.activity.setContent { MaterialTheme { ItineraryMapDialog(trip, 0, onDismiss = {}) } } }
        rule.onNodeWithText("1 hoạt động chưa có vị trí", substring = true).assertExists()
        rule.onNodeWithText("Mang nước").assertExists()
        rule.onNodeWithText("Toàn chuyến").performClick()
        rule.onNodeWithText("2 hoạt động chưa có vị trí", substring = true).assertExists()
        rule.onNodeWithText("Đặt bàn trước").assertExists()
        rule.onNodeWithText("Ngày 2", substring = false).performClick()
        rule.onNodeWithText("Mang nước").assertDoesNotExist()
        rule.onNodeWithText("Đặt bàn trước").assertExists()
        rule.onNodeWithText("Tính đường đi ngày này").performClick()
        rule.onNodeWithText("Cần hai hoạt động liên tiếp có vị trí.").assertExists()
    }
}
