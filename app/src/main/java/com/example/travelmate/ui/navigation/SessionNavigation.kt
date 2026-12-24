package com.example.travelmate.ui.navigation

private val authenticationRoutes = setOf(
    Screen.Login.route, Screen.SignUp.route, Screen.ForgotPassword.route,
    Screen.EmailSent.route, Screen.Onboarding.route, Screen.InterestSelection.route,
    Screen.CompleteProfile.route
)

/** Preserve a restored feature screen when the authenticated account has not changed. */
internal fun shouldNavigateForSession(currentRoute: String?, targetRoute: String, accountChanged: Boolean = false): Boolean {
    if (accountChanged || currentRoute == null) return true
    if (currentRoute == targetRoute) return false
    return when (targetRoute) {
        Screen.Main.route -> currentRoute in authenticationRoutes
        Screen.Login.route -> currentRoute !in authenticationRoutes
        Screen.CompleteProfile.route -> currentRoute !in setOf(Screen.Onboarding.route, Screen.InterestSelection.route)
        else -> true
    }
}
