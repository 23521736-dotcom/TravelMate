package com.example.travelmate.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CccdUtilsTest {

    @Test
    fun parseCccdQr_acceptsCompleteValidPayload() {
        val result = CccdUtils.parseCccdQr(
            "079123456789|123456789|NGUYEN VAN A|01011990|Nam|Ha Noi|01012020"
        )

        assertNotNull(result)
        assertEquals("079123456789", result?.docNumber)
        assertEquals("900101", result?.dobYyMmDd)
        assertEquals("300101", result?.expiryYyMmDd)
    }

    @Test
    fun parseCccdQr_rejectsMalformedOrImpossiblePayload() {
        assertNull(CccdUtils.parseCccdQr("07912345678A|123|NGUYEN VAN A|01011990|Nam|Ha Noi|01012020"))
        assertNull(CccdUtils.parseCccdQr("079123456789|123|NGUYEN VAN A|31022000|Nam|Ha Noi|01012020"))
        assertNull(CccdUtils.parseCccdQr("079123456789|123|NGUYEN VAN A|01012020|Nam|Ha Noi|01012019"))
    }
}
