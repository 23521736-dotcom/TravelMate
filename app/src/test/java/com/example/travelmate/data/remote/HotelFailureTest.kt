package com.example.travelmate.data.remote
import com.example.travelmate.domain.model.HotelFailure
import org.junit.Assert.assertEquals
import org.junit.Test
class HotelFailureTest {
    @Test fun upstream404IsNotMissingFunction() { assertEquals(HotelFailure.PROVIDER, hotelFailureFor(404, "UPSTREAM_ERROR")) }
    @Test fun missingFunctionIsConfiguration() { assertEquals(HotelFailure.CONFIGURATION, hotelFailureFor(404, "NOT_FOUND")) }
    @Test fun upstreamAuthAndQuotaAreRecognized() {
        assertEquals(HotelFailure.AUTHORIZATION, hotelFailureFor(502, "UPSTREAM_AUTH"))
        assertEquals(HotelFailure.LIMIT, hotelFailureFor(429, "RATE_LIMIT"))
    }
}
