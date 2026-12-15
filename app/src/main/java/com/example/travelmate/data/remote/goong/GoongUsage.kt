package com.example.travelmate.data.remote.goong

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** Session diagnostics; not account-wide billing. Never stores queries or keys. */
@Singleton
class GoongUsage @Inject constructor() {
    private val counts = ConcurrentHashMap<String, AtomicInteger>()
    fun record(path: String) { counts.getOrPut(path) { AtomicInteger() }.incrementAndGet() }
    fun snapshot(): Map<String, Int> = counts.mapValues { it.value.get() }
}
