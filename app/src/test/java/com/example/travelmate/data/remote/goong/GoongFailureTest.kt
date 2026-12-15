package com.example.travelmate.data.remote.goong

import com.example.travelmate.domain.model.MapFailureReason
import com.example.travelmate.domain.model.MapServiceException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class GoongFailureTest {
    @Test fun httpFailuresBecomeDomainErrors() = runBlocking {
        listOf(403 to MapFailureReason.ACCESS_DENIED, 429 to MapFailureReason.QUOTA,
            503 to MapFailureReason.SERVICE_UNAVAILABLE).forEach { (code, expected) ->
            val error = runCatching { goongRequest<Unit> { throw HttpException(Response.error<Any>(code, "".toResponseBody())) } }.exceptionOrNull()
            assertEquals(expected, (error as MapServiceException).reason)
        }
    }
    @Test fun networkErrorDoesNotExposeRequestUrl() = runBlocking {
        val error = runCatching { goongRequest<Unit> { throw IOException("https://host?api_key=secret") } }.exceptionOrNull() as MapServiceException
        assertEquals(MapFailureReason.NETWORK, error.reason)
        assertFalse(error.message.orEmpty().contains("secret"))
    }
    @Test fun cancellationRemainsCancellation() = runBlocking {
        val cancelled = CancellationException("user left screen")
        val error = runCatching { goongRequest<Unit> { throw cancelled } }.exceptionOrNull()
        assertSame(cancelled, error)
    }
}
