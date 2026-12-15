package com.example.travelmate.domain.repository

import com.example.travelmate.domain.model.Stay
import com.example.travelmate.util.NetworkResult
import kotlinx.coroutines.flow.Flow

interface StayRepository {
    fun observeStays(tripId: String): Flow<NetworkResult<List<Stay>>>
    fun saveStay(stay: Stay): Flow<NetworkResult<Stay>>
    fun deleteStay(tripId: String, stayId: String): Flow<NetworkResult<Unit>>
}
