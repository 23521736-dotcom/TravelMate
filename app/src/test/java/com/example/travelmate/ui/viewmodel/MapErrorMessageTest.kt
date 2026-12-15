package com.example.travelmate.ui.viewmodel

import java.io.IOException
import com.example.travelmate.domain.model.MapFailureReason
import com.example.travelmate.domain.model.MapServiceException
import org.junit.Assert.*
import org.junit.Test

class MapErrorMessageTest {
    @Test fun connectionErrorsDoNotExposeRequestUrls() {
        val message = mapErrorMessage(MapServiceException(MapFailureReason.NETWORK, IOException("https://example.test?api_key=private")))
        assertFalse(message.contains("private"))
        assertTrue(message.contains("kết nối"))
    }
    @Test fun quotaAndAuthenticationHaveDifferentMessages() {
        val quota = mapErrorMessage(MapServiceException(MapFailureReason.QUOTA))
        val auth = mapErrorMessage(MapServiceException(MapFailureReason.ACCESS_DENIED))
        assertNotEquals(quota, auth)
        assertTrue(quota.contains("giới hạn"))
        assertTrue(auth.contains("quyền"))
    }
    @Test fun validationErrorsKeepTheirActionableExplanation() {
        assertEquals("Hãy chọn điểm xuất phát trước.", mapErrorMessage(IllegalArgumentException("Hãy chọn điểm xuất phát trước.")))
    }
}
