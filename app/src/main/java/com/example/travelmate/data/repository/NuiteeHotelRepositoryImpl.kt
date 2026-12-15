package com.example.travelmate.data.repository

import com.example.travelmate.data.mapper.toHotelDetails
import com.example.travelmate.data.mapper.toHotelRateQuotes
import com.example.travelmate.data.mapper.toHotelReviews
import com.example.travelmate.data.mapper.toHotelSummaries
import com.example.travelmate.data.remote.NuiteeEdgeClient
import com.example.travelmate.domain.model.HotelRateSearch
import com.example.travelmate.domain.model.HotelSearchQuery
import com.example.travelmate.domain.model.HotelSummary
import com.example.travelmate.domain.repository.HotelRepository
import com.example.travelmate.util.NetworkResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

@Singleton
class NuiteeHotelRepositoryImpl @Inject constructor(
    private val client: NuiteeEdgeClient
) : HotelRepository {

    override fun search(query: HotelSearchQuery): Flow<NetworkResult<List<HotelSummary>>> = perform {
        when (query) {
            is HotelSearchQuery.Nearby -> client.searchHotels(query.latitude, query.longitude, query.radiusKm, query.limit)
            is HotelSearchQuery.City -> client.searchHotelsByCity(query.city, query.countryCode, query.limit)
        }.toHotelSummaries()
    }

    override fun getDetails(hotelId: String) = perform {
        require(hotelId.isNotBlank()) { "hotelId không được để trống." }
        client.hotelDetail(hotelId).toHotelDetails(hotelId)
    }

    override fun getReviews(hotelId: String, language: String) = perform {
        require(hotelId.isNotBlank()) { "hotelId không được để trống." }
        client.hotelReviews(hotelId, language).toHotelReviews()
    }

    override fun getRates(request: HotelRateSearch) = perform {
        client.hotelRates(request).toHotelRateQuotes()
    }

    private fun <T> perform(block: suspend () -> T): Flow<NetworkResult<T>> = flow {
        emit(NetworkResult.Loading)
        try {
            emit(NetworkResult.Success(block()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emit(NetworkResult.Error(error.message ?: "Không tải được dữ liệu khách sạn.", error))
        }
    }.flowOn(Dispatchers.IO)
}
