package com.example.travelmate.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.storage.storage
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseService @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    private val bucketName = "Travelmate_images"

    fun publicUrl(path: String): String = supabaseClient.storage.from(bucketName).publicUrl(path)

    fun pathOf(url: String): String? {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val base = runCatching { java.net.URI(com.example.travelmate.BuildConfig.SUPABASE_URL) }.getOrNull() ?: return null
        val prefix = "/storage/v1/object/public/$bucketName/"
        if (uri.scheme != "https" || uri.host != base.host || !uri.path.startsWith(prefix)) return null
        return uri.path.removePrefix(prefix).takeIf { it.isNotBlank() && ".." !in it && !it.startsWith('/') }
    }

    suspend fun tripFiles(tripId: String): List<String> {
        require(tripId.isNotBlank() && '/' !in tripId && ".." !in tripId)
        val result = mutableListOf<String>()
        for (prefix in listOf("gallery/$tripId", "trips/$tripId", "trips/$tripId/activities")) {
            var pageOffset = 0
            do {
                val page = supabaseClient.storage.from(bucketName).list(prefix) { limit = 100; offset = pageOffset }
                result += page.filter { it.id != null && '/' !in it.name && ".." !in it.name }.map { "$prefix/${it.name}" }
                pageOffset += page.size
            } while (page.size == 100)
        }
        return result.distinct()
    }

    suspend fun deleteImages(paths: List<String>) {
        val owned = paths.distinct()
        require(owned.all { !it.startsWith('/') && ".." !in it && it.substringBefore('/') in setOf("gallery", "activities", "covers", "reviews", "profiles", "trips") }) {
            "Đường dẫn ảnh không hợp lệ."
        }
        if (owned.isNotEmpty()) {
            owned.chunked(100).forEach { batch -> supabaseClient.storage.from(bucketName).delete(batch) }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val client = okhttp3.OkHttpClient.Builder().callTimeout(20, java.util.concurrent.TimeUnit.SECONDS).build()
                owned.forEach { path ->
                    client.newCall(okhttp3.Request.Builder().url(publicUrl(path)).header("Cache-Control", "no-cache").head().build()).execute().use { response ->
                        check(response.code in listOf(400, 404)) { "Chưa xác nhận xóa được file ảnh (${response.code}). Có thể thử lại." }
                    }
                }
            }
        }
    }

    suspend fun uploadImage(path: String, byteArray: ByteArray): String {
        val bucket = supabaseClient.storage.from(bucketName)
        bucket.upload(path, byteArray, upsert = true)
        return bucket.publicUrl(path)
    }
}
