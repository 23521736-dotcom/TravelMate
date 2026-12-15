package com.example.travelmate.di

import com.example.travelmate.data.remote.goong.GoongRequestInterceptor
import com.example.travelmate.data.remote.goong.AndroidDeviceLocationProvider
import com.example.travelmate.data.remote.goong.GoongApiService
import com.example.travelmate.data.repository.GoongPlaceRepository
import com.example.travelmate.data.repository.GoongRoutingRepository
import com.example.travelmate.data.repository.PlaceSearchRepositoryImpl
import com.example.travelmate.domain.repository.DeviceLocationProvider
import com.example.travelmate.domain.repository.MapPlaceRepository
import com.example.travelmate.domain.repository.PlaceSearchRepository
import com.example.travelmate.domain.repository.RoutingRepository
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
object GoongModule {
    @Provides
    fun provideDeviceLocation(impl: AndroidDeviceLocationProvider): DeviceLocationProvider = impl
    @Provides
    fun provideSearchRepository(impl: PlaceSearchRepositoryImpl): PlaceSearchRepository = impl

    @Provides
    fun providePlaceRepository(impl: GoongPlaceRepository): MapPlaceRepository = impl

    @Provides
    fun provideRoutingRepository(impl: GoongRoutingRepository): RoutingRepository = impl

    @Provides
    @Singleton
    fun provideApi(@Named("GoongRetrofit") retrofit: Retrofit): GoongApiService =
        retrofit.create(GoongApiService::class.java)

    @Provides
    @Singleton
    @Named("GoongClient")
    fun provideClient(interceptor: GoongRequestInterceptor): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(interceptor)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Provides
    @Singleton
    @Named("GoongRetrofit")
    fun provideRetrofit(@Named("GoongClient") client: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://rsapi.goong.io/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
}
