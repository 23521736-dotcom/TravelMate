package com.example.travelmate.data.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Bounded, process-local cache. Failures never enter the cache; no prices persist to disk. */
internal class HotelMemoryCache {
    private data class Entry(val value: Any, val expires: Long)
    private val entries = LinkedHashMap<String, Entry>(64, .75f, true)
    private val mutex = Mutex()
    @Suppress("UNCHECKED_CAST")
    suspend fun <T : Any> get(key: String, ttlMillis: Long, force: Boolean = false, load: suspend () -> T): T = mutex.withLock {
        val now = System.nanoTime() / 1_000_000
        if (!force) entries[key]?.takeIf { it.expires > now }?.let { return@withLock it.value as T }
        val value = load()
        entries[key] = Entry(value, System.nanoTime() / 1_000_000 + ttlMillis)
        while (entries.size > 64) entries.remove(entries.keys.first())
        value
    }
}
