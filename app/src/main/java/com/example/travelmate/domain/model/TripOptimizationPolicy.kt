package com.example.travelmate.domain.model

/** Product limits verified with real three-point and ten-point Goong V2 requests. */
object TripOptimizationPolicy {
    const val MIN_STOPS = 3
    const val MAX_STOPS = 10
    fun supports(count: Int): Boolean = count in MIN_STOPS..MAX_STOPS
}
