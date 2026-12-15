package com.example.travelmate.data.remote.goong

import com.example.travelmate.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton

/** REST and map tiles are configured independently; no request is made by this class. */
@Singleton
class GoongConfig @Inject constructor() {
    val enabled: Boolean get() = BuildConfig.GOONG_ENABLED
    internal val restApiKey: String get() = BuildConfig.GOONG_REST_API_KEY.trim()
    val mapTilesKey: String get() = BuildConfig.GOONG_MAP_TILES_KEY.trim()
    val restAvailable: Boolean get() = enabled && restApiKey.isNotEmpty()
    val mapAvailable: Boolean get() = enabled && mapTilesKey.isNotEmpty()
}
