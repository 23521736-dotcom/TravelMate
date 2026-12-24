package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Category
import com.example.travelmate.domain.model.Destination
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.util.NetworkResult
import com.example.travelmate.util.normalizeVietnamese
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.travelmate.domain.repository.GeoapifyRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import javax.inject.Inject

enum class SearchMode {
    ALL, FIRESTORE_ONLY, GEOAPIFY_ONLINE
}

data class ExploreUiState(
    val destinations: List<Destination> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val filteredDestinations: List<Destination> = emptyList(),
    val geoapifyDestinations: List<Destination> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedCategory: String = "All",
    val searchQuery: String = "",
    val searchMode: SearchMode = SearchMode.ALL,
    val isGeoapifyLoading: Boolean = false,
    val onlineSearchError: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val destinationRepository: DestinationRepository,
    private val placeSearchRepository: com.example.travelmate.domain.repository.PlaceSearchRepository,
    private val history: com.example.travelmate.domain.repository.SearchHistoryRepository,
    private val auth: com.example.travelmate.domain.repository.AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private var geoapifyJob: Job? = null

    init {
        _uiState.update { it.copy(categories = listOf("All") + Category.values().map { it.displayName }) }
        fetchDestinations()
        viewModelScope.launch { auth.getCurrentUser()?.uid?.let { uid -> history.searches(uid).collect { values -> _uiState.update { it.copy(recentSearches = values) } } } }
    }

    private fun fetchDestinations() {
        viewModelScope.launch {
            destinationRepository.getDestinations().collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isLoading = true) }
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(
                            isLoading = false,
                            destinations = result.data,
                            error = null,
                            filteredDestinations = result.data
                        )}
                        applyFilters()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = result.message) }
                    }
                }
            }
        }
    }

    fun rememberSearch() { viewModelScope.launch { auth.getCurrentUser()?.uid?.let { history.rememberSearch(it, _uiState.value.searchQuery) } } }
    fun removeRecent(query: String) { viewModelScope.launch { auth.getCurrentUser()?.uid?.let { history.removeSearch(it, query) } } }
    fun clearRecent() { viewModelScope.launch { auth.getCurrentUser()?.uid?.let { history.clearSearches(it) } } }
    fun onSearchQueryChange(query: String) {
        if (_uiState.value.searchQuery == query) return
        _uiState.update { it.copy(searchQuery = query, geoapifyDestinations = emptyList(), isGeoapifyLoading = false, onlineSearchError = null) }
        applyFilters()
        searchGeoapify(query)
    }

    fun onSearchModeSelect(mode: SearchMode) {
        _uiState.update { it.copy(searchMode = mode) }
        searchGeoapify(_uiState.value.searchQuery)
    }

    private fun searchGeoapify(query: String) {
        geoapifyJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 3 || _uiState.value.searchMode == SearchMode.FIRESTORE_ONLY) {
            _uiState.update { it.copy(geoapifyDestinations = emptyList(), isGeoapifyLoading = false) }
            return
        }

        geoapifyJob = viewModelScope.launch {
            delay(500)
            placeSearchRepository.search(trimmed).collect { result ->
                when (result) {
                    is NetworkResult.Loading -> _uiState.update { it.copy(isGeoapifyLoading = true) }
                    is NetworkResult.Success -> _uiState.update { it.copy(isGeoapifyLoading = false, geoapifyDestinations = result.data, onlineSearchError = null) }
                    is NetworkResult.Error -> _uiState.update { it.copy(isGeoapifyLoading = false, onlineSearchError = result.message) }
                }
            }
        }
    }

    fun onCategorySelect(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
        applyFilters()
    }

    private fun applyFilters() {
        val query = _uiState.value.searchQuery.normalizeVietnamese()
        val category = _uiState.value.selectedCategory
        
        val filtered = _uiState.value.destinations.filter { dest ->
            val matchesQuery = dest.name.normalizeVietnamese().contains(query) || 
                               dest.location.normalizeVietnamese().contains(query)
            val matchesCategory = category == "All" || 
                                  dest.categories.any { it.displayName == category }
            matchesQuery && matchesCategory
        }
        _uiState.update { it.copy(filteredDestinations = filtered) }
    }
}
