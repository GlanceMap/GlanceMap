package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import java.io.File

/**
 * What the server said about each elevation tile or routing file when the phone downloaded it (ETag, Last-Modified,
 * length), kept per file URL: a file shared by several maps has one record that every map reads. A record only
 * applies while the local file keeps the size and modification time it had when it was installed, so a file
 * replaced by an import or a folder copy is never compared against the server copy it no longer is.
 */
internal class PhoneOfflineRemoteFileRecords(
    private val preferences: SharedPreferences,
) {
    private data class Record(
        @field:SerializedName("etag") val entityTag: String?,
        @field:SerializedName("modified") val lastModifiedMillis: Long?,
        @field:SerializedName("length") val contentLengthBytes: Long?,
        @field:SerializedName("local_size") val localSizeBytes: Long,
        @field:SerializedName("local_modified") val localModifiedMillis: Long,
    )

    private val gson = Gson()

    /** The metadata recorded for [request] while [local] is still the file that was installed with it. */
    fun find(
        request: PhoneOfflineRemoteFileRequest,
        local: File,
    ): PhoneOfflineRemoteFileMetadata? {
        val record =
            read(request.url)?.takeIf {
                it.localSizeBytes == local.length() && it.localModifiedMillis == local.lastModified()
            }
        return record?.let {
            PhoneOfflineRemoteFileMetadata(
                url = request.url,
                fileName = request.fileName,
                entityTag = it.entityTag,
                lastModifiedMillis = it.lastModifiedMillis,
                contentLengthBytes = it.contentLengthBytes,
            )
        }
    }

    /** Remembers [metadata] for the file just installed at [local]. */
    fun record(
        local: File,
        metadata: PhoneOfflineRemoteFileMetadata,
    ) {
        if (!metadata.isComparable() || metadata.httpStatusCode != null) return
        val record =
            Record(
                entityTag = metadata.entityTag,
                lastModifiedMillis = metadata.lastModifiedMillis,
                contentLengthBytes = metadata.contentLengthBytes,
                localSizeBytes = local.length(),
                localModifiedMillis = local.lastModified(),
            )
        preferences.edit().putString(metadata.url, gson.toJson(record)).apply()
    }

    private fun read(url: String): Record? =
        preferences.getString(url, null)?.let { json ->
            try {
                gson.fromJson(json, Record::class.java)
            } catch (_: JsonParseException) {
                null
            }
        }

    companion object {
        private const val PREFERENCES_NAME = "phone_offline_remote_files"

        fun create(context: Context): PhoneOfflineRemoteFileRecords =
            PhoneOfflineRemoteFileRecords(
                context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
            )
    }
}
