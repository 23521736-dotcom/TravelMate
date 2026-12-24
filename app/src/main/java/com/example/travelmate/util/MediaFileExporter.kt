package com.example.travelmate.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.travelmate.domain.model.MediaPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

object MediaFileExporter {
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
    private suspend fun bytes(photo: MediaPhoto): ByteArray = withContext(Dispatchers.IO) {
        require(photo.url.startsWith("https://")) { "Đường dẫn ảnh không hợp lệ." }
        client.newCall(Request.Builder().url(photo.url).build()).execute().use { response ->
            check(response.isSuccessful) { "Không tải được ảnh (${response.code})." }
            val body = response.body ?: error("Ảnh không có dữ liệu.")
            require(body.contentLength() <= 20 * 1024 * 1024) { "Ảnh quá lớn để chia sẻ hoặc tải về." }
            val result = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(result.size() + count <= 20 * 1024 * 1024) { "Ảnh quá lớn." }
                    result.write(buffer, 0, count)
                }
            }
            result.toByteArray()
        }
    }
    suspend fun save(context: Context, photo: MediaPhoto, uri: Uri) = withContext(Dispatchers.IO) {
        val data = bytes(photo)
        context.contentResolver.openOutputStream(uri)?.use { it.write(data) } ?: error("Không mở được nơi lưu ảnh.")
    }
    suspend fun share(context: Context, photos: List<MediaPhoto>): ArrayList<Uri> = withContext(Dispatchers.IO) {
        require(photos.size in 1..10) { "Mỗi lần chia sẻ từ 1 đến 10 ảnh." }
        val folder = File(context.cacheDir, "shared_media").apply { mkdirs() }
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
        ArrayList(photos.map { photo ->
            val file = File(folder, "TravelMate_${java.util.UUID.randomUUID()}.jpg")
            file.writeBytes(bytes(photo))
            FileProvider.getUriForFile(context, context.packageName + ".mediafiles", file)
        })
    }
}
