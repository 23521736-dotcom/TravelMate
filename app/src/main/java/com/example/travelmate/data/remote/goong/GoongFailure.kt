package com.example.travelmate.data.remote.goong

import com.example.travelmate.domain.model.MapFailureReason
import com.example.travelmate.domain.model.MapServiceException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

internal suspend fun <T> goongRequest(block: suspend () -> T): T = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: HttpException) {
    val reason = when (error.code()) {
        401, 403 -> MapFailureReason.ACCESS_DENIED
        429 -> MapFailureReason.QUOTA
        in 500..599 -> MapFailureReason.SERVICE_UNAVAILABLE
        else -> MapFailureReason.INVALID_RESPONSE
    }
    throw MapServiceException(reason, error)
} catch (error: IOException) {
    throw MapServiceException(MapFailureReason.NETWORK, error)
} catch (error: SerializationException) {
    throw MapServiceException(MapFailureReason.INVALID_RESPONSE, error)
}
