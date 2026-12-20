package com.glancemap.glancemapcompanionapp.map.offline

import android.content.SharedPreferences

/** A file of the linked map folder, as its provider describes it. */
internal data class MbtilesFolderDocument(
    val uri: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
)

/**
 * Remembers what became of the linked folder's `.mbtiles` files. They can hold several gigabytes,
 * so an unchanged one is not read or copied again at every start. Mapsforge maps keep their check
 * by content. A later version that accepts more files must use another preferences file, or files
 * refused here stay refused. Accepting vector files moved it to a second file (see
 * [PhoneOfflineMapFolderSource]).
 */
internal class MbtilesFolderMemory(
    private val preferences: SharedPreferences,
) {
    fun synchronize(
        document: MbtilesFolderDocument,
        storedSizes: () -> Set<Long>,
        synchronize: () -> PhoneOfflineMapFolderSyncResult,
    ): PhoneOfflineMapFolderSyncResult {
        // Some providers give no size or date; their files are checked each time.
        val known = document.sizeBytes > 0 && document.modifiedMillis > 0
        val revision = "${document.sizeBytes}:${document.modifiedMillis}:"
        val outcome =
            preferences
                .getString(document.uri, null)
                ?.takeIf { known && it.startsWith(revision) }
                ?.removePrefix(revision)
        val refused = REFUSALS.firstOrNull { it.name == outcome }
        return when {
            refused != null -> PhoneOfflineMapFolderSyncResult(error = refused)
            outcome == STORED && document.sizeBytes in storedSizes() ->
                PhoneOfflineMapFolderSyncResult(skippedCount = 1)
            else -> synchronize().also { if (known) remember(document.uri, revision, it) }
        }
    }

    fun clear() = preferences.edit().clear().apply()

    private fun remember(
        uri: String,
        revision: String,
        result: PhoneOfflineMapFolderSyncResult,
    ) {
        val outcome = if (result.error == null) STORED else result.error.takeIf { it in REFUSALS }?.name
        preferences.edit().putString(uri, outcome?.let { revision + it }).apply()
    }

    private companion object {
        const val STORED = "stored"
        val REFUSALS = setOf(PhoneOfflineMapError.INVALID)
    }
}
