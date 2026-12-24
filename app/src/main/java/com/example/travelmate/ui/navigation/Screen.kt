package com.example.travelmate.ui.navigation

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object SignUp : Screen("signup")
    object ForgotPassword : Screen("forgot_password")
    object EmailSent : Screen("email_sent")
    object Onboarding : Screen("onboarding")
    object InterestSelection : Screen("interest_selection")
    object Wishlist : Screen("wishlist")
    object Main : Screen("main")
    object EditProfile : Screen("edit_profile")
    object CompleteProfile : Screen("complete_profile")
    object PlanTrip : Screen("plan_trip")
    object TripDetail : Screen("trip_detail/{tripId}?tab={tab}&day={day}&map={map}") {
        fun createRoute(tripId: String, tab: Int = 0, day: Int = 0, map: Boolean = false) =
            "trip_detail/${android.net.Uri.encode(tripId)}?tab=${tab.coerceIn(0, 4)}&day=${day.coerceAtLeast(0)}&map=$map"
    }
    object StaySearch : Screen("stay_search/{tripId}") {
        fun createRoute(tripId: String) = "stay_search/$tripId"
    }
    object StayDetail : Screen("stay_detail/{tripId}/{placeId}") {
        fun createRoute(tripId: String, placeId: String) = "stay_detail/$tripId/$placeId"
    }
    object SaveStay : Screen("save_stay/{tripId}/{placeId}") {
        fun createRoute(tripId: String, placeId: String) = "save_stay/$tripId/$placeId"
    }
    object AddExpense : Screen("add_expense?tripId={tripId}&expenseId={expenseId}") {
        fun createRoute(tripId: String? = null, expenseId: String? = null) = "add_expense?tripId=${android.net.Uri.encode(tripId.orEmpty())}&expenseId=${android.net.Uri.encode(expenseId.orEmpty())}"
    }
    object PhotoLibrary : Screen("photo_library?tripId={tripId}") {
        fun createRoute(tripId: String? = null) = "photo_library?tripId=${android.net.Uri.encode(tripId.orEmpty())}"
    }
    object ExpenseHistory : Screen("expense_history")
    object EditTrip : Screen("edit_trip/{tripId}") {
        fun createRoute(tripId: String) = "edit_trip/$tripId"
    }
    object ManageMembers : Screen("manage_members/{tripId}") {
        fun createRoute(tripId: String) = "manage_members/$tripId"
    }
    object TripHistory : Screen("trip_history/{tripId}") {
        fun createRoute(tripId: String) = "trip_history/$tripId"
    }
    object JoinTrip : Screen("join_trip")
    object DestinationDetail : Screen("destination_detail/{destinationId}") {
        fun createRoute(destinationId: String) = "destination_detail/${android.net.Uri.encode(destinationId)}"
    }
    object Notifications : Screen("notifications")
    object NotificationDetail : Screen("notification_detail/{notificationId}") {
        fun createRoute(notificationId: String) = "notification_detail/$notificationId"
    }
    object SyncStatus : Screen("sync_status")
    object Settings : Screen("settings")
    object Policy : Screen("policy")
    object MyReviews : Screen("my_reviews")
    object WriteReview : Screen("write_review/{destinationId}?reviewId={reviewId}") {
        fun createRoute(destinationId: String, reviewId: String? = null) = "write_review/${android.net.Uri.encode(destinationId)}?reviewId=${android.net.Uri.encode(reviewId.orEmpty())}"
    }
}
