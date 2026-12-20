package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.HotelDetails
import com.example.travelmate.domain.model.HotelRateQuote
import com.example.travelmate.domain.model.HotelRateSearch
import com.example.travelmate.domain.model.HotelReview
import com.example.travelmate.domain.model.HotelSearchQuery
import com.example.travelmate.domain.model.HotelSummary
import com.example.travelmate.util.NetworkResult
import kotlinx.coroutines.flow.Flow

/** Provider-neutral contract used by the accommodation feature. */
interface HotelRepository {
    fun search(query: HotelSearchQuery, forceRefresh: Boolean = false): Flow<NetworkResult<com.example.travelmate.domain.model.HotelSearchPage>>
    fun getDetails(hotelId: String): Flow<NetworkResult<HotelDetails>>
    fun getReviews(hotelId: String, language: String = "vi"): Flow<NetworkResult<List<HotelReview>>>
    fun getRates(request: HotelRateSearch): Flow<NetworkResult<List<HotelRateQuote>>>
}
