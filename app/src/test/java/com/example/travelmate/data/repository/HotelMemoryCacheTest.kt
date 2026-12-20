package com.example.travelmate.data.repository
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
class HotelMemoryCacheTest {
    @Test fun concurrentDuplicateRequestsLoadOnce() = runBlocking {
        val cache = HotelMemoryCache(); var calls = 0
        (1..5).map { async { cache.get("query", 10000) { calls++; delay(10); "hotel" } } }.awaitAll()
        assertEquals(1, calls)
    }
    @Test fun refreshBypassesCachedResultsAndFailuresAreNotCached() = runBlocking {
        val cache = HotelMemoryCache(); var calls = 0
        cache.get("query", 10000) { calls++; "old" }
        assertEquals("new", cache.get("query", 10000, true) { calls++; "new" })
        try { cache.get("failure", 10000) { error("fail") } } catch (_: IllegalStateException) {}
        assertEquals("ok", cache.get("failure", 10000) { "ok" })
        assertEquals(2, calls)
    }
}
