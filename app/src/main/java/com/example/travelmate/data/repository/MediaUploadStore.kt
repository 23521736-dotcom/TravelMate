package com.example.travelmate.data.repository

import android.content.Context
import com.example.travelmate.domain.model.MediaUploadDraft
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Foreground recovery of picked URI operations; never starts an implicit background upload. */
@Singleton
class MediaUploadStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("media_upload_operations", Context.MODE_PRIVATE)
    @Synchronized fun list(uid: String): List<MediaUploadDraft> {
        val rows = runCatching { JSONArray(preferences.getString(uid, "[]")) }.getOrElse { JSONArray() }
        return (0 until rows.length()).mapNotNull { index -> runCatching {
            val row = rows.getJSONObject(index)
            MediaUploadDraft(row.getString("id"), row.getString("tripId"), row.getString("uri"), row.getString("fileName"), row.getLong("createdAt"))
        }.getOrNull() }
    }
    @Synchronized fun put(uid: String, draft: MediaUploadDraft) { save(uid, list(uid).filterNot { it.id == draft.id } + draft) }
    @Synchronized fun remove(uid: String, id: String) { save(uid, list(uid).filterNot { it.id == id }) }
    private fun save(uid: String, rows: List<MediaUploadDraft>) {
        val data = JSONArray()
        rows.forEach { row -> data.put(JSONObject().put("id", row.id).put("tripId", row.tripId).put("uri", row.uri).put("fileName", row.fileName).put("createdAt", row.createdAt)) }
        check(preferences.edit().putString(uid, data.toString()).commit()) { "Không lưu được thao tác ảnh. Kiểm tra dung lượng thiết bị." }
    }
}
