package com.example.travelmate.data.remote.goong

import java.io.IOException
import javax.inject.Inject
import okhttp3.Interceptor
import okhttp3.Response

/** Fails before network I/O when disabled or unconfigured, including in release builds. */
class GoongRequestInterceptor @Inject constructor(
    private val config: GoongConfig,
    private val usage: GoongUsage
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (!config.enabled) throw IOException("Goong chưa được bật trong cấu hình ứng dụng.")
        if (!config.restAvailable) throw IOException("Chưa cấu hình GOONG_REST_API_KEY.")

        val request = chain.request()
        if (request.url.scheme != "https" || request.url.host != "rsapi.goong.io") {
            throw IOException("Địa chỉ Goong REST API không hợp lệ.")
        }
        val url = request.url.newBuilder()
            .setQueryParameter("api_key", config.restApiKey)
            .build()
        usage.record(request.url.encodedPath)
        return chain.proceed(request.newBuilder().url(url).build())
    }
}
