package com.example.travelmate.data.repository

import com.example.travelmate.domain.model.Destination
import com.example.travelmate.domain.repository.GeoapifyRepository
import com.example.travelmate.domain.repository.MapPlaceRepository
import com.example.travelmate.domain.repository.PlaceSearchRepository
import com.example.travelmate.util.NetworkResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

/** Select one provider before searching; provider errors never trigger another paid search. */
@Singleton
class PlaceSearchRepositoryImpl @Inject constructor(
    private val goong: MapPlaceRepository,
    private val geoapify: GeoapifyRepository
) : PlaceSearchRepository {
    override fun search(query: String): Flow<NetworkResult<List<Destination>>> {
        if (!goong.available) return geoapify.searchPlacesOnline(query)
        return flow {
            emit(NetworkResult.Loading)
            try { emit(NetworkResult.Success(goong.autocomplete(query))) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { emit(NetworkResult.Error(e.message ?: "Không tìm được địa điểm.", e)) }
        }.flowOn(Dispatchers.IO)
    }
}
