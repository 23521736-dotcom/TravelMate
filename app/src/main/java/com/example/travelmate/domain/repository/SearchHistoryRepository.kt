package com.example.travelmate.domain.repository

import kotlinx.coroutines.flow.Flow

interface SearchHistoryRepository {
    fun searches(userId: String): Flow<List<String>>
    suspend fun rememberSearch(userId: String, query: String)
    suspend fun removeSearch(userId: String, query: String)
    suspend fun clearSearches(userId: String)
}
