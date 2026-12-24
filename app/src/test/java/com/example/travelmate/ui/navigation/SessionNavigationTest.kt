package com.example.travelmate.ui.navigation

import org.junit.Assert.*
import org.junit.Test

class SessionNavigationTest {
    @Test fun restoringAFeatureDoesNotResetItToHome() {
        assertFalse(shouldNavigateForSession(Screen.TripDetail.route, Screen.Main.route))
        assertFalse(shouldNavigateForSession(Screen.PlanTrip.route, Screen.Main.route))
        assertFalse(shouldNavigateForSession(Screen.Main.route, Screen.Main.route))
    }
    @Test fun signInAndSignOutStillNavigate() {
        assertTrue(shouldNavigateForSession(Screen.Login.route, Screen.Main.route))
        assertTrue(shouldNavigateForSession(Screen.TripDetail.route, Screen.Login.route))
        assertTrue(shouldNavigateForSession(Screen.TripDetail.route, Screen.Main.route, accountChanged = true))
    }
    @Test fun authFormsArePreservedUntilSessionChanges() {
        assertFalse(shouldNavigateForSession(Screen.SignUp.route, Screen.Login.route))
        assertTrue(shouldNavigateForSession(null, Screen.Login.route))
    }
}
