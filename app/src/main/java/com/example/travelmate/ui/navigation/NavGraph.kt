package com.example.travelmate.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.ui.screen.*
import com.example.travelmate.ui.viewmodel.AuthViewModel
import com.example.travelmate.ui.viewmodel.StayViewModel
import kotlinx.coroutines.flow.first

@Composable
fun NavGraph(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    authViewModel: AuthViewModel
) {
    val authUiState by authViewModel.uiState.collectAsState()
    var lastAccount by rememberSaveable { mutableStateOf<String?>(null) }

    // Automatic Session Navigation Listener
    LaunchedEffect(authUiState.isCheckingSession, authUiState.user?.uid,
        authUiState.user?.displayName.isNullOrEmpty(), authUiState.user?.interests.isNullOrEmpty(),
        authUiState.isAwaitingEmailVerification) {
        if (!authUiState.isCheckingSession) {
            val user = authUiState.user
            val targetRoute = when {
                user != null && !authUiState.isAwaitingEmailVerification -> {
                    if (user.displayName.isNullOrEmpty() || user.interests.isEmpty()) Screen.CompleteProfile.route
                    else Screen.Main.route
                }
                else -> Screen.Login.route
            }

            val accountChanged = lastAccount != null && lastAccount != user?.uid
            lastAccount = user?.uid
            val currentRoute = navController.currentBackStackEntryFlow.first().destination.route
            if (shouldNavigateForSession(currentRoute, targetRoute, accountChanged)) {
                android.util.Log.d("NavGraph", "Navigating from $currentRoute to $targetRoute")
                navController.navigate(targetRoute) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Screen.Login.route,
            modifier = modifier
        ) {
            composable(Screen.Login.route) {
                LoginScreen(
                    viewModel = authViewModel,
                    onLoginClick = { 
                        val user = authViewModel.uiState.value.user
                        android.util.Log.d("NavGraph", "onLoginClick: user=$user, isFirstTime=${authUiState.isFirstTime}")
                        when {
                            authUiState.isFirstTime -> {
                                navController.navigate(Screen.Onboarding.route)
                            }
                            user != null && (user.displayName.isNullOrEmpty() || user.interests.isEmpty()) -> {
                                navController.navigate(Screen.CompleteProfile.route)
                            }
                            else -> {
                                navController.navigate(Screen.Main.route)
                            }
                        }
                    },
                    onForgotPasswordClick = { navController.navigate(Screen.ForgotPassword.route) },
                    onSignUpClick = { navController.navigate(Screen.SignUp.route) }
                )
            }
            composable(Screen.Onboarding.route) {
                OnboardingScreen(
                    onNext = { 
                        authViewModel.completeOnboarding()
                        navController.navigate(Screen.CompleteProfile.route)
                    }
                )
            }
            composable(Screen.CompleteProfile.route) {
                CompleteProfileScreen(
                    onComplete = { 
                        navController.navigate(Screen.Main.route) {
                            popUpTo(Screen.CompleteProfile.route) { inclusive = true }
                        }
                    },
                    viewModel = authViewModel
                )
            }
            composable(Screen.SignUp.route) {
                SignUpScreen(
                    viewModel = authViewModel,
                    onBackClick = { navController.popBackStack() },
                    onLoginClick = { navController.navigate(Screen.Login.route) }
                )
            }
            composable(Screen.ForgotPassword.route) {
                ForgotPasswordScreen(
                    viewModel = authViewModel,
                    onBackClick = { navController.popBackStack() },
                    onLoginClick = { navController.navigate(Screen.Login.route) }
                )
            }
            composable(Screen.Main.route) {
                MainContainer(
                    authViewModel = authViewModel,
                    onLogoutClick = { 
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onPlanTripClick = { navController.navigate(Screen.PlanTrip.route) },
                    onTripSectionClick = { id, tab, day, map -> navController.navigate(Screen.TripDetail.createRoute(id, tab, day, map)) },
                    onExpenseEditClick = { id, trip -> navController.navigate(Screen.AddExpense.createRoute(trip, id)) },
                    onTripExpenseClick = { id -> navController.navigate(Screen.AddExpense.createRoute(id)) },
                    onTripClick = { id -> 
                        navController.navigate(Screen.TripDetail.createRoute(id))
                    },
                    onEditProfileClick = { navController.navigate(Screen.EditProfile.route) },
                    onWishlistClick = { navController.navigate(Screen.Wishlist.route) },
                    onPhotoLibraryClick = { navController.navigate(Screen.PhotoLibrary.createRoute()) },
                    onMyReviewsClick = { navController.navigate(Screen.MyReviews.route) },
                    onAddExpenseClick = { navController.navigate(Screen.AddExpense.createRoute()) },
                    onDestinationClick = { id -> 
                        navController.navigate(Screen.DestinationDetail.createRoute(id))
                    },
                    onNotificationsClick = {
                        navController.navigate(Screen.Notifications.route)
                    },
                    onSettingsClick = {
                        navController.navigate(Screen.Settings.route)
                    },
                    onJoinTripClick = {
                        navController.navigate(Screen.JoinTrip.route)
                    }
                )
            }
            composable(Screen.JoinTrip.route) {
                JoinTripScreen(
                    onBackClick = { navController.popBackStack() },
                    onJoinSuccess = { tripId ->
                        navController.navigate(Screen.TripDetail.createRoute(tripId)) {
                            popUpTo(Screen.JoinTrip.route) { inclusive = true }
                        }
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    onBackClick = { navController.popBackStack() },
                    onSyncStatusClick = { navController.navigate(Screen.SyncStatus.route) },
                    onPolicyClick = { navController.navigate(Screen.Policy.route) }
                )
            }
            composable(Screen.Wishlist.route) {
                WishlistScreen(
                    authViewModel = authViewModel,
                    onBackClick = { navController.popBackStack() },
                    onDestinationClick = { id -> 
                        navController.navigate(Screen.DestinationDetail.createRoute(id))
                    }
                )
            }
            composable(Screen.Policy.route) {
                PolicyScreen(onBackClick = { navController.popBackStack() })
            }
            composable(Screen.MyReviews.route) {
                MyReviewsScreen(
                    onEditClick = { review -> navController.navigate(Screen.WriteReview.createRoute(review.destinationId, review.id)) },
                    onBackClick = { navController.popBackStack() },
                    onDestinationClick = { id ->
                        navController.navigate(Screen.DestinationDetail.createRoute(id))
                    }
                )
            }
            composable(Screen.EditProfile.route) {
                EditProfileScreen(
                    viewModel = authViewModel,
                    onBackClick = { navController.popBackStack() },
                    onSaveSuccess = { navController.popBackStack() }
                )
            }
            composable(Screen.PlanTrip.route + "?destinationId={destinationId}") { backStackEntry ->
                val destinationId = backStackEntry.arguments?.getString("destinationId")
                PlanTripScreen(
                    onBackClick = { navController.popBackStack() },
                    onComplete = { tripId -> 
                        navController.navigate(Screen.TripDetail.createRoute(tripId)) {
                            popUpTo(Screen.PlanTrip.route) { inclusive = true }
                        }
                    },
                    destinationId = destinationId
                )
            }
            composable(
                route = Screen.TripDetail.route,
                arguments = listOf(
                    navArgument("tripId") { type = NavType.StringType },
                    navArgument("tab") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("day") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("map") { type = NavType.BoolType; defaultValue = false }
                )
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getString("tripId") ?: ""
                TripDetailScreen(
                    tripId = tripId,
                    initialTab = backStackEntry.arguments?.getInt("tab") ?: 0,
                    initialDay = backStackEntry.arguments?.getInt("day") ?: 0,
                    initialMap = backStackEntry.arguments?.getBoolean("map") ?: false,
                    onBackClick = { navController.popBackStack() },
                    onEditClick = { navController.navigate(Screen.EditTrip.createRoute(tripId)) },
                    onManageMembersClick = { navController.navigate(Screen.ManageMembers.createRoute(tripId)) },
                    onHistoryClick = { navController.navigate(Screen.TripHistory.createRoute(tripId)) },
                    onAddExpenseClick = { navController.navigate(Screen.AddExpense.createRoute(tripId)) },
                    onEditExpenseClick = { id -> navController.navigate(Screen.AddExpense.createRoute(tripId, id)) },
                    onFindStayClick = { navController.navigate(Screen.StaySearch.createRoute(tripId)) },
                    onPhotoLibraryClick = { navController.navigate(Screen.PhotoLibrary.createRoute(tripId)) },
                    onViewDestination = { id -> navController.navigate(Screen.DestinationDetail.createRoute(id)) },
                    onDeleteTripSuccess = { navController.popBackStack(Screen.Main.route, false) }
                )
            }
            composable(
                route = Screen.StaySearch.route,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getString("tripId").orEmpty()
                StaySearchScreen(
                    tripId = tripId,
                    onBackClick = { navController.popBackStack() },
                    onPlaceClick = { placeId -> navController.navigate(Screen.StayDetail.createRoute(tripId, placeId)) }
                )
            }
            composable(route = Screen.StayDetail.route, arguments = listOf(navArgument("tripId") { type = NavType.StringType }, navArgument("placeId") { type = NavType.StringType })) { entry ->
                val tripId = entry.arguments?.getString("tripId").orEmpty()
                StayDetailScreen(
                    tripId = tripId,
                    hotelId = entry.arguments?.getString("placeId").orEmpty(),
                    onBackClick = { navController.popBackStack() },
                    onReserveClick = { navController.navigate(Screen.SaveStay.createRoute(tripId, entry.arguments?.getString("placeId").orEmpty())) }
                )
            }
            composable(route = Screen.SaveStay.route, arguments = listOf(navArgument("tripId") { type = NavType.StringType }, navArgument("placeId") { type = NavType.StringType })) { entry ->
                val tripId = entry.arguments?.getString("tripId").orEmpty()
                val hotelId = entry.arguments?.getString("placeId").orEmpty()
                val tripEntry = remember(tripId) { navController.getBackStackEntry(Screen.TripDetail.route) }
                val tripStayViewModel: StayViewModel = hiltViewModel(tripEntry)
                SaveStayScreen(
                    tripId = tripId,
                    hotelId = hotelId,
                    onBackClick = { navController.popBackStack() },
                    onSave = {
                        tripStayViewModel.observe(tripId)
                        navController.popBackStack(Screen.TripDetail.route, false)
                    }
                )
            }
            composable(
                route = Screen.ManageMembers.route,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getString("tripId") ?: ""
                ManageMembersScreen(
                    tripId = tripId,
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.TripHistory.route,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getString("tripId") ?: ""
                TripHistoryScreen(
                    tripId = tripId,
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable(Screen.PhotoLibrary.route, arguments = listOf(navArgument("tripId") { type = NavType.StringType; defaultValue = "" })) { entry ->
                PhotoLibraryScreen(tripId = entry.arguments?.getString("tripId")?.takeIf { it.isNotBlank() },
                    onBackClick = { navController.popBackStack() },
                    onOpenTrip = { id -> navController.navigate(Screen.TripDetail.createRoute(id, tab = 4)) })
            }
            composable(Screen.SyncStatus.route) {
                SyncStatusScreen(onBack = { navController.popBackStack() }, onPhotos = { navController.navigate(Screen.PhotoLibrary.createRoute()) })
            }
            composable(Screen.ExpenseHistory.route) {
                ExpenseScreen(onAddExpenseClick = { navController.navigate(Screen.AddExpense.createRoute()) },
                    onBackClick = { navController.popBackStack() },
                    onExpenseClick = { id, trip -> navController.navigate(Screen.AddExpense.createRoute(trip, id)) })
            }
            composable(Screen.AddExpense.route, arguments = listOf(
                navArgument("tripId") { type = NavType.StringType; defaultValue = "" },
                navArgument("expenseId") { type = NavType.StringType; defaultValue = "" }
            )) { entry ->
                AddExpenseScreen(tripId = entry.arguments?.getString("tripId")?.takeIf { it.isNotBlank() },
                    expenseId = entry.arguments?.getString("expenseId")?.takeIf { it.isNotBlank() },
                    onBackClick = { navController.popBackStack() }, onSaveClick = { navController.popBackStack() })
            }
            composable(
                route = Screen.EditTrip.route,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getString("tripId") ?: ""
                EditTripScreen(
                    tripId = tripId,
                    onCloseClick = { navController.popBackStack() },
                    onSaveClick = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.DestinationDetail.route,
                arguments = listOf(navArgument("destinationId") { type = NavType.StringType })
            ) { backStackEntry ->
                val destinationId = backStackEntry.arguments?.getString("destinationId") ?: ""
                DestinationDetailScreen(
                    destinationId = destinationId,
                    onBackClick = { navController.popBackStack() },
                    onPlanTripClick = { 
                        navController.navigate(Screen.PlanTrip.route + "?destinationId=$destinationId")
                    },
                    onWriteReviewClick = { id ->
                        navController.navigate(Screen.WriteReview.createRoute(id))
                    }
                )
            }
            composable(Screen.Notifications.route) {
                NotificationScreen(
                    onBackClick = { navController.popBackStack() },
                    onNotificationClick = { id ->
                        navController.navigate(Screen.NotificationDetail.createRoute(id))
                    }
                )
            }
            composable(
                route = Screen.NotificationDetail.route,
                arguments = listOf(navArgument("notificationId") { type = NavType.StringType })
            ) { backStackEntry ->
                val notificationId = backStackEntry.arguments?.getString("notificationId") ?: ""
                NotificationDetailScreen(
                    notificationId = notificationId,
                    onBackClick = { navController.popBackStack() },
                    onActionClick = { type, id ->
                        if (id != null) {
                            when(type) {
                                "monthly_budget" -> navController.navigate(Screen.ExpenseHistory.route)
                                "budget" -> if (id == "expenses") navController.navigate(Screen.ExpenseHistory.route) else navController.navigate(Screen.TripDetail.createRoute(id, tab = 3))
                                "trip_start", "role_change" -> navController.navigate(Screen.TripDetail.createRoute(id))
                                "destination" -> navController.navigate(Screen.DestinationDetail.createRoute(id))
                                "explore", "promotion" -> {
                                    if (id.startsWith("landmark_")) {
                                        navController.navigate(Screen.DestinationDetail.createRoute(id))
                                    } else {
                                        navController.navigate(Screen.Main.route)
                                    }
                                }
                                else -> navController.navigate(Screen.Main.route)
                            }
                        }
                    }
                )
            }
            composable(
                route = Screen.WriteReview.route,
                arguments = listOf(navArgument("destinationId") { type = NavType.StringType }, navArgument("reviewId") { type = NavType.StringType; defaultValue = "" })
            ) { backStackEntry ->
                val destinationId = backStackEntry.arguments?.getString("destinationId") ?: ""
                WriteReviewScreen(
                    reviewId = backStackEntry.arguments?.getString("reviewId")?.takeIf { it.isNotBlank() },
                    destinationId = destinationId,
                    onBackClick = { navController.popBackStack() },
                    onSuccess = { navController.popBackStack() }
                )
            }
        }

        // Display SplashScreen overlay while checking session
        if (authUiState.isCheckingSession) {
            SplashScreen()
        }
    }
}
