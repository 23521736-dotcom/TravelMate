package com.example.travelmate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelmate.domain.model.Destination
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.util.NetworkResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

data class WishlistState(val destinations: List<Destination> = emptyList(), val loading: Boolean = true,
    val error: String? = null, val missing: Int = 0, val more: Boolean = false)

@HiltViewModel
class WishlistViewModel @Inject constructor(private val auth: AuthRepository, private val repository: DestinationRepository) : ViewModel() {
    private val state = MutableStateFlow(WishlistState())
    val uiState = state.asStateFlow()
    private var accountUid: String? = null
    private var ids = emptyList<String>()
    private var offset = 0
    private var pageJob: Job? = null
    private var generation = 0
    init { viewModelScope.launch {
        auth.observeUser().map { it?.uid to it?.wishlistIds.orEmpty() }.distinctUntilChanged().collect { (uid, values) ->
            accountUid = uid
            generation++
            pageJob?.cancel()
            ids = values.distinct(); offset = 0; state.value = WishlistState(loading = false, more = ids.isNotEmpty()); loadMore()
        }
    } }
    fun refresh() { generation++; pageJob?.cancel(); offset = 0; state.value = WishlistState(loading = false, more = ids.isNotEmpty()); loadMore() }
    fun loadMore() {
        if (state.value.loading || offset >= ids.size) { if (ids.isEmpty()) state.update { it.copy(loading = false) }; return }
        val uid = accountUid ?: return
        state.update { it.copy(loading = true, error = null) }
        val version = generation
        val page = ids.drop(offset).take(20)
        pageJob = viewModelScope.launch {
            try {
                val gate = Semaphore(3)
                val results = page.map { id -> async { gate.withPermit {
                    val saved = try { repository.savedDestination(uid, id) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { null }
                    saved?.let { NetworkResult.Success(it) }
                        ?: repository.getDestinationById(id).first { it !is NetworkResult.Loading }
                } } }.awaitAll()
                if (version != generation) return@launch
                offset += page.size
                val loaded = results.filterIsInstance<NetworkResult.Success<Destination>>().map { it.data }
                state.update { it.copy(destinations = (it.destinations + loaded).distinctBy(Destination::id), missing = it.missing + page.size - loaded.size,
                    more = offset < ids.size, error = if (loaded.size < page.size) "Một số địa điểm chưa tải được. Có thể thử lại khi kết nối ổn định." else null) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (version == generation) state.update { it.copy(error = e.message ?: "Chưa tải được địa điểm yêu thích.") } }
            finally { if (version == generation) state.update { it.copy(loading = false) } }
        }
    }
}
