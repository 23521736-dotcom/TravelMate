package com.example.travelmate.di

import com.example.travelmate.data.remote.GroqApiService
import com.example.travelmate.data.remote.NuiteeGatewayApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private val SUPABASE_URL get() = com.example.travelmate.BuildConfig.SUPABASE_URL

    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient {
        return createSupabaseClient(
            supabaseUrl = SUPABASE_URL,
            supabaseKey = com.example.travelmate.BuildConfig.SUPABASE_KEY
        ) {
            install(Postgrest)
            install(Storage)
        }
    }

    @Provides
    @Singleton
    @javax.inject.Named("NuiteeGatewayRetrofit")
    fun provideNuiteeGatewayRetrofit(json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl("$SUPABASE_URL/functions/v1/")
            .client(OkHttpClient.Builder().connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS).callTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideNuiteeGatewayApi(
        @javax.inject.Named("NuiteeGatewayRetrofit") retrofit: Retrofit
    ): NuiteeGatewayApi = retrofit.create(NuiteeGatewayApi::class.java)

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(loggingInterceptor: HttpLoggingInterceptor): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://api.groq.com/openai/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideGroqApiService(retrofit: Retrofit): GroqApiService {
        return retrofit.create(GroqApiService::class.java)
    }

    @Provides
    @Singleton
    @javax.inject.Named("GeoapifyRetrofit")
    fun provideGeoapifyRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://api.geoapify.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideGeoapifyApiService(@javax.inject.Named("GeoapifyRetrofit") retrofit: Retrofit): com.example.travelmate.data.remote.GeoapifyApiService {
        return retrofit.create(com.example.travelmate.data.remote.GeoapifyApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideImageSearchApiService(@javax.inject.Named("GeoapifyRetrofit") retrofit: Retrofit): com.example.travelmate.data.remote.ImageSearchApiService {
        // BaseUrl is overridden in @GET annotations in ImageSearchApiService, so we can reuse a Retrofit instance
        return retrofit.create(com.example.travelmate.data.remote.ImageSearchApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideWeatherApiService(@javax.inject.Named("GeoapifyRetrofit") retrofit: Retrofit): com.example.travelmate.data.remote.WeatherApiService {
        return retrofit.create(com.example.travelmate.data.remote.WeatherApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideWikipediaApiService(@javax.inject.Named("GeoapifyRetrofit") retrofit: Retrofit): com.example.travelmate.data.remote.WikipediaApiService {
        return retrofit.create(com.example.travelmate.data.remote.WikipediaApiService::class.java)
    }
}
