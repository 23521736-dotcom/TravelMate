package com.example.travelmate.home

import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.travelmate.MainActivity
import com.example.travelmate.ui.navigation.Screen
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Checks the actual route patterns without accessing live accounts or hotel services. */
class HomeNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var controller: NavHostController

    private fun show() {
        rule.runOnUiThread {
            rule.activity.setContent {
                controller = rememberNavController()
                NavHost(controller, startDestination = "test-home") {
                    composable("test-home") { Text("Home") }
                    composable(Screen.TripDetail.route, arguments = listOf(
                        navArgument("tripId") { type = NavType.StringType },
                        navArgument("tab") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("day") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("map") { type = NavType.BoolType; defaultValue = false }
                    )) { Text("Trip") }
                    composable(Screen.StaySearch.route) { Text("Search") }
                    composable(Screen.SaveStay.route) { Text("Save") }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun shortcutsPassTripTabDayAndMapArguments() {
        show()
        rule.runOnIdle {
            controller.navigate(Screen.TripDetail.createRoute("trip with space", tab = 1, day = 2, map = true))
        }
        rule.waitForIdle()
        rule.runOnIdle {
            val args = controller.currentBackStackEntry!!.arguments!!
            assertEquals("trip with space", args.getString("tripId"))
            assertEquals(1, args.getInt("tab"))
            assertEquals(2, args.getInt("day"))
            assertTrue(args.getBoolean("map"))
        }
    }

    @Test fun savingStayReturnsToTheTripWithItsOriginalArguments() {
        show()
        rule.runOnIdle {
            controller.navigate(Screen.TripDetail.createRoute("trip", tab = 2, day = 3))
            controller.navigate(Screen.StaySearch.createRoute("trip"))
            controller.navigate(Screen.SaveStay.createRoute("trip", "hotel"))
            val parent = controller.getBackStackEntry(Screen.TripDetail.route)
            assertEquals("trip", parent.arguments!!.getString("tripId"))
            assertTrue(controller.popBackStack(Screen.TripDetail.route, false))
        }
        rule.waitForIdle()
        rule.runOnIdle {
            val entry = controller.currentBackStackEntry!!
            assertEquals(Screen.TripDetail.route, entry.destination.route)
            assertEquals(2, entry.arguments!!.getInt("tab"))
            assertEquals(3, entry.arguments!!.getInt("day"))
        }
    }
}
