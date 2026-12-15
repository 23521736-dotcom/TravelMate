package com.example.travelmate.data.remote.goong

import kotlinx.coroutines.*
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class GoongRequestStoreTest {
    private val response = buildJsonObject { put("status", "OK") }
    @Test fun concurrentIdenticalRequestsLoadOnce() = runBlocking {
        val store = GoongRequestStore()
        var calls = 0
        (1..10).map { async { store.get("same", 10000) { calls++; delay(10); response } } }.awaitAll()
        assertEquals(1, calls)
        assertEquals(9, store.cacheHits.get())
    }
    @Test fun expiredEntryIsLoadedAgain() = runBlocking {
        val store = GoongRequestStore()
        var calls = 0
        repeat(2) { store.get("same", 0) { calls++; response } }
        assertEquals(2, calls)
    }
    @Test fun failedRequestIsNotCached() = runBlocking {
        val store = GoongRequestStore()
        var calls = 0
        repeat(2) { runCatching { store.get("same", 10000) { calls++; error("provider unavailable") } } }
        assertEquals(2, calls)
    }
    @Test fun malformedSuccessfulResponseIsNotCached() = runBlocking {
        val store = GoongRequestStore()
        var calls = 0
        repeat(2) {
            runCatching {
                store.get("malformed", 10000, validate = { error("missing response fields") }) { calls++; response }
            }
        }
        assertEquals(2, calls)
        assertEquals(0, store.cacheHits.get())
    }
}
