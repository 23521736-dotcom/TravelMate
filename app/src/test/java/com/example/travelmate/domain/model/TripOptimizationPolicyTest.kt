package com.example.travelmate.domain.model

import org.junit.Assert.*
import org.junit.Test

class TripOptimizationPolicyTest {
    @Test fun supportsRealVerifiedLowerAndUpperBound() {
        assertTrue(TripOptimizationPolicy.supports(3))
        assertTrue(TripOptimizationPolicy.supports(10))
    }
    @Test fun doesNotPadShortTripsOrSendLargeOnes() {
        assertFalse(TripOptimizationPolicy.supports(2))
        assertFalse(TripOptimizationPolicy.supports(11))
    }
}
