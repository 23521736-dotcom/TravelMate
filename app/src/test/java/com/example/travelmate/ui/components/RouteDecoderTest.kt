package com.example.travelmate.ui.components

import org.junit.Assert.*
import org.junit.Test

class RouteDecoderTest {
    @Test fun decodesKnownPolyline5Fixture() {
        val points = decodeRoute("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertEquals(38.5, points.first().latitude, 0.00001)
        assertEquals(-120.2, points.first().longitude, 0.00001)
        assertEquals(43.252, points.last().latitude, 0.00001)
    }
    @Test fun truncatedGeometryDoesNotCrashUI() { assertTrue(decodeRoute("~~~~").isEmpty()) }
}
