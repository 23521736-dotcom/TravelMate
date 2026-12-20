package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.*
import com.example.travelmate.domain.repository.*
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class HomeUiState(
    val user: User? = null,
    val trips: List<Trip> = emptyList(),
    val selectedTrip: Trip? = null,
    val destinations: List<Destination> = emptyList(),
    val savedOfflineDestinations: List<Destination> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val stays: List<Stay> = emptyList(),
    val unread: Int = 0,
    val canEdit: Boolean = false,
    val tripsLoaded: Boolean = false,
    val staysLoaded: Boolean = false,
    val expensesLoaded: Boolean = false,
    val destinationsLoading: Boolean = true,
    val tripError: String? = null,
    val staysError: String? = null,
    val expensesError: String? = null,
    val destinationError: String? = null,
    val notificationError: String? = null,
    val now: Long = System.currentTimeMillis()
) {
    /** Clear dependent data in the same update that changes the selected trip. */
    fun select(trip: Trip?): HomeUiState = if (selectedTrip?.id == trip?.id) copy(selectedTrip = trip) else copy(
        selectedTrip = trip, expenses = emptyList(), stays = emptyList(), canEdit = false,
        staysLoaded = false, expensesLoaded = false, staysError = null, expensesError = null
    )
}

/** Observes only while Home is visible. No Goong, hotel shopping or notification writes. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val destinations: DestinationRepository,
    private val trips: TripRepository,
    private val notifications: NotificationRepository,
    private val stays: StayRepository,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val state = MutableStateFlow(HomeUiState())
    val uiState = state.asStateFlow()
    private var job: Job? = null
    private var uid: String? = null

    fun start() {
        if (job?.isActive == true) return
        state.update { it.copy(canEdit = false) }
        job = viewModelScope.launch {
            supervisorScope {
                launch {
                    while (isActive) {
                        state.update { it.select(selectHomeTrip(it.trips, saved["trip"])).copy(now = System.currentTimeMillis()) }
                        delay(60_000)
                    }
                }
                launch {
                    destinations.getRecommendedDestinations(24).safely().collect { result ->
                        when (result) {
                            is NetworkResult.Success -> state.update { it.copy(destinations = result.data, destinationsLoading = false, destinationError = null) }
                            is NetworkResult.Error -> state.update { it.copy(destinationsLoading = false, destinationError = result.message) }
                            else -> Unit
                        }
                    }
                }
                launch {
                    destinations.getSavedOfflineDestinations().safely().collect { result ->
                        if (result is NetworkResult.Success) state.update { it.copy(savedOfflineDestinations = result.data) }
                    }
                }
                launch {
                    auth.observeUser().onEach(::updateUser).map { it?.uid }.distinctUntilChanged()
                        .catch { state.update { it.copy(tripsLoaded = true, tripError = "Chưa tải được tài khoản.") } }
                        .collectLatest { account ->
                            if (account == null) state.update { it.copy(tripsLoaded = true) }
                            else observeAccount(account)
                        }
                }
            }
        }
    }

    private fun updateUser(user: User?) {
        if (uid == user?.uid) state.update { it.copy(user = user) }
        else {
            uid = user?.uid
            if (saved.get<String>("account") != user?.uid) saved["trip"] = null
            saved["account"] = user?.uid
            state.update {
                HomeUiState(user = user, destinations = it.destinations, savedOfflineDestinations = it.savedOfflineDestinations,
                    destinationsLoading = it.destinationsLoading, destinationError = it.destinationError)
            }
        }
    }

    private suspend fun observeAccount(account: String) = coroutineScope {
        launch {
            trips.getUserTrips(account).safely().collect { result ->
                if (uid == account) when (result) {
                    is NetworkResult.Success -> state.update {
                        it.select(selectHomeTrip(result.data, saved["trip"])).copy(trips = result.data, tripsLoaded = true, tripError = null)
                    }
                    is NetworkResult.Error -> state.update { it.copy(tripsLoaded = true, tripError = result.message) }
                    else -> Unit
                }
            }
        }
        launch {
            notifications.getUnreadNotifications(account).safely().collect { result ->
                if (uid == account) when (result) {
                    is NetworkResult.Success -> state.update { it.copy(unread = result.data.size, notificationError = null) }
                    is NetworkResult.Error -> state.update { it.copy(notificationError = result.message) }
                    else -> Unit
                }
            }
        }
        launch {
            state.map { it.selectedTrip?.id }.distinctUntilChanged().collectLatest { id ->
                if (id != null) observeTrip(account, id)
            }
        }
    }

    private suspend fun observeTrip(account: String, id: String) = coroutineScope {
        launch {
            trips.getTripExpenses(id).safely().collect { result ->
                if (isSelected(account, id)) when (result) {
                    is NetworkResult.Success -> state.update { it.copy(expenses = result.data, expensesLoaded = true, expensesError = null) }
                    is NetworkResult.Error -> state.update { it.copy(expensesLoaded = true, expensesError = result.message) }
                    else -> Unit
                }
            }
        }
        launch {
            stays.observeStays(id).safely().collect { result ->
                if (isSelected(account, id)) when (result) {
                    is NetworkResult.Success -> state.update { it.copy(stays = result.data, staysLoaded = true, staysError = null) }
                    is NetworkResult.Error -> state.update { it.copy(staysLoaded = true, staysError = result.message) }
                    else -> Unit
                }
            }
        }
        launch {
            trips.getTripMembers(id).safely().collect { result ->
                if (isSelected(account, id)) state.update { current ->
                    current.copy(canEdit = result is NetworkResult.Success && result.data.any { member ->
                        member.userId == account && member.status == TripMember.STATUS_JOINED &&
                            member.role in listOf(TripMember.ROLE_OWNER, TripMember.ROLE_EDITOR)
                    })
                }
            }
        }
    }

    private fun isSelected(account: String, id: String) = uid == account && state.value.selectedTrip?.id == id
    fun chooseTrip(id: String) {
        saved["trip"] = id
        state.update { it.select(selectHomeTrip(it.trips, id)) }
    }
    fun stop() { job?.cancel(); job = null }
    fun refreshData() { stop(); start() }
}

private fun <T> Flow<NetworkResult<T>>.safely(): Flow<NetworkResult<T>> = catch { error ->
    emit(NetworkResult.Error("Chưa tải được dữ liệu.", error))
}
