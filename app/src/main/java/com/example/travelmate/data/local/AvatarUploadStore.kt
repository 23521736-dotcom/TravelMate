package com.example.travelmate.data.local

import android.content.Context
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AvatarUpload(val id: String, val previousUrl: String?, val conflict: Boolean = false)

@Singleton
class AvatarUploadStore @Inject constructor(@ApplicationContext context: Context) {
    private val directory = File(context.noBackupFilesDir, "avatar-uploads")

    @Synchronized
    fun stage(uid: String, previousUrl: String?, jpeg: ByteArray) {
        require(jpeg.isNotEmpty() && jpeg.size <= 2 * 1024 * 1024) { "Ảnh đại diện vượt giới hạn 2 MB." }
        check(pending(uid) == null) { "Ảnh đại diện trước đang chờ. Hãy mở Trạng thái đồng bộ để kiểm tra." }
        write(uid, AvatarUpload(UUID.randomUUID().toString(), previousUrl), jpeg)
    }

    @Synchronized
    fun pending(uid: String): AvatarUpload? = read(uid) { header, _ -> header }

    @Synchronized
    fun image(uid: String, id: String): ByteArray? = read(uid) { header, input ->
        if (header.id == id) input.readBytes() else null
    }

    @Synchronized
    fun markConflict(uid: String, draft: AvatarUpload) {
        val jpeg = image(uid, draft.id) ?: return
        write(uid, draft.copy(conflict = true), jpeg)
    }

    @Synchronized
    fun remove(uid: String, id: String, onlyConflict: Boolean = false): Boolean {
        val draft = pending(uid) ?: return false
        if (draft.id != id || (onlyConflict && !draft.conflict)) return false
        file(uid).delete()
        return true
    }

    private fun file(uid: String): AtomicFile {
        require(uid.isNotBlank() && '/' !in uid && '\\' !in uid)
        return AtomicFile(File(directory, "$uid.pending"))
    }

    private fun <T> read(uid: String, decode: (AvatarUpload, DataInputStream) -> T): T? {
        val stream = try { file(uid).openRead() } catch (_: FileNotFoundException) { return null }
        return DataInputStream(stream).use { decode(Json.decodeFromString(it.readUTF()), it) }
    }

    private fun write(uid: String, draft: AvatarUpload, jpeg: ByteArray) {
        val record = file(uid)
        val stream = record.startWrite()
        try {
            val output = DataOutputStream(stream)
            output.writeUTF(Json.encodeToString(draft))
            output.write(jpeg)
            output.flush()
            record.finishWrite(stream)
        } catch (error: Exception) {
            record.failWrite(stream)
            throw error
        }
    }
}
