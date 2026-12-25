package com.example.travelmate.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.travelmate.domain.model.User
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class PreferenceDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) : com.example.travelmate.domain.repository.SearchHistoryRepository {
    private val IS_DARK_MODE = booleanPreferencesKey("is_dark_mode")
    private val USER_DATA = stringPreferencesKey("user_data")
    private val IS_FIRST_TIME = booleanPreferencesKey("is_first_time")
    private val json = Json { ignoreUnknownKeys = true }

    val isFirstTime: Flow<Boolean> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[IS_FIRST_TIME] ?: true
        }

    suspend fun setFirstTime(isFirst: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_FIRST_TIME] = isFirst
        }
    }

    val isDarkMode: Flow<Boolean> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[IS_DARK_MODE] ?: false
        }

    suspend fun setDarkMode(isDark: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_DARK_MODE] = isDark
        }
    }

    val currentUser: Flow<User?> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[USER_DATA]?.let {
                try {
                    json.decodeFromString<User>(it)
                } catch (e: Exception) {
                    null
                }
            }
        }

    suspend fun saveUser(user: User) {
        context.dataStore.edit { preferences ->
            preferences[USER_DATA] = json.encodeToString(user)
        }
    }

    suspend fun clearUser() {
        context.dataStore.edit { preferences ->
            preferences.remove(USER_DATA)
        }
    }

    suspend fun cacheAvatar(uid: String, url: String) {
        context.dataStore.edit { preferences ->
            val previous = preferences[USER_DATA]?.let { runCatching { json.decodeFromString<User>(it) }.getOrNull() }
            if (previous?.uid == uid) preferences[USER_DATA] = json.encodeToString(previous.copy(photoUrl = url))
        }
    }
    override fun searches(userId: String): Flow<List<String>> = context.dataStore.data.map { values ->
        runCatching { json.decodeFromString<List<String>>(values[stringPreferencesKey("searches_$userId")] ?: "[]") }.getOrDefault(emptyList())
    }
    private suspend fun changeSearches(userId: String, transform: (List<String>) -> List<String>) {
        require(userId.isNotBlank())
        val key = stringPreferencesKey("searches_$userId")
        context.dataStore.edit { values ->
            val previous = runCatching { json.decodeFromString<List<String>>(values[key] ?: "[]") }.getOrDefault(emptyList())
            values[key] = json.encodeToString(transform(previous).distinct().take(20))
        }
    }
    override suspend fun rememberSearch(userId: String, query: String) {
        val value = query.trim().take(120)
        if (value.length >= 3) changeSearches(userId) { listOf(value) + it.filterNot { row -> row.equals(value, true) } }
    }
    override suspend fun removeSearch(userId: String, query: String) = changeSearches(userId) { it - query }
    override suspend fun clearSearches(userId: String) = changeSearches(userId) { emptyList() }

}
