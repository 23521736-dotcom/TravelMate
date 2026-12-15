package com.example.travelmate.data.remote.goong

import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/** Bounded session cache. Mutex coalesces duplicates; waiting callers remain cancellable.
 * No cache is persisted while provider storage terms remain unconfirmed.
 */
@Singleton
class GoongRequestStore @Inject constructor() {
    private data class Entry(val value: JsonObject, val expiresAt: Long)
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, Entry>(128, 0.75f, true)
    val cacheHits = AtomicInteger(0)
    private fun now(): Long = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())
    suspend fun get(key: String, ttlMillis: Long, validate: (JsonObject) -> Unit = {}, load: suspend () -> JsonObject): JsonObject = mutex.withLock {
        entries[key]?.takeIf { it.expiresAt > now() }?.let {
            cacheHits.incrementAndGet()
            return@withLock it.value
        }
        val value = goongRequest { load() }.checkGoongStatus()
        validate(value)
        entries[key] = Entry(value, now() + ttlMillis)
        while (entries.size > 128) entries.remove(entries.keys.first())
        value
    }
}
