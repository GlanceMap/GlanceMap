package com.glancemap.glancemapwearos.data.repository

import android.content.Context
import android.util.Log
import com.glancemap.glancemapwearos.data.repository.internal.sha256Hex
import com.glancemap.glancemapwearos.presentation.features.gpx.normalizeUserFacingGpxText
import com.glancemap.glancemapwearos.presentation.features.gpx.parseGpxData
import com.glancemap.shared.transfer.WatchActivityEntry
import com.glancemap.shared.transfer.WatchActivityListResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * The watch's side of activity sync with the phone: lists saved recordings, sends the ones the phone
 * asks for over the existing GPX export channel, and sends each new recording by itself when the
 * phone turned automatic import on.
 *
 * Sending is a single attempt. The phone lists the watch again when its Library opens, so a
 * recording missed while the phone was away is offered or imported then.
 */
class WatchActivityPhoneSync(
    context: Context,
    private val gpxRepository: GpxRepositoryImpl,
    private val gpxExportRepository: GpxExportRepository,
    private val scope: CoroutineScope,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val catalogMutex = Mutex()
    private val sendMutex = Mutex()

    /** Set by the phone with every list request; off until a phone turns it on. */
    var autoImport: Boolean
        get() = prefs.getBoolean(KEY_AUTO_IMPORT, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_IMPORT, value).apply()

    /**
     * Recordings, newest first, and the checksums of the other GPX files, so the phone can show which of its
     * routes the watch holds. Checksums and stats are cached per file until it changes.
     */
    suspend fun list(requestId: String): WatchActivityListResult =
        catalogMutex.withLock {
            withContext(Dispatchers.IO) {
                val renames = gpxRepository.renames
                // Read before the files: one renamed meanwhile is not in this list, and must not be forgotten for it.
                val renamed = renames.renamed()
                val files = gpxRepository.listGpxFiles()
                val names = files.mapTo(HashSet()) { it.name }
                val stale =
                    prefs.all.keys.filter { it.startsWith(ENTRY_PREFIX) && it.removePrefix(ENTRY_PREFIX) !in names }
                if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach(::remove) }.apply()
                val rows = files.map { file -> cached(file) ?: read(file) }
                renames.forget(renamed - rows.mapNotNullTo(HashSet()) { it.entry?.sha256 ?: it.routeSha })
                val activities =
                    rows.mapNotNull { it.entry }.map { it.copy(earlierSha256s = renames.earlierThan(it.sha256)) }
                WatchActivityListResult(requestId, activities, rows.mapNotNull { it.routeSha })
            }
        }

    /** Sends the named recordings one after another; names not in the watch's GPX folder are ignored. */
    fun send(fileNames: List<String>) {
        if (fileNames.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            sendMutex.withLock {
                val files = gpxRepository.listGpxFiles().associateBy { it.name }
                fileNames.mapNotNull(files::get).forEach { file ->
                    val title = cached(file)?.entry?.title
                    gpxExportRepository
                        .sendGpxToPhone(file = file, displayName = title ?: file.nameWithoutExtension)
                        .onFailure { Log.d(TAG, "Activity send failed: ${it.message}") }
                }
            }
        }
    }

    /** Called once a recording is saved: the phone gets it straight away when automatic import is on. */
    fun onRecordingSaved(fileName: String) {
        if (autoImport) send(listOf(fileName))
    }

    /** A file read before and unchanged since; its entry is null when it is not a recording. */
    private class CatalogRow(
        val entry: WatchActivityEntry?,
        /** The checksum of a planned route; null for a recording or an unreadable file. */
        val routeSha: String? = null,
    )

    private fun cached(file: File): CatalogRow? =
        prefs.getString(ENTRY_PREFIX + file.name, null)?.let { json ->
            runCatching { cachedRow(JSONObject(json), file) }.getOrNull()
        }

    private fun cachedRow(
        cached: JSONObject,
        file: File,
    ): CatalogRow? =
        when {
            cached.getLong("modified") != file.lastModified() || cached.getLong("size") != file.length() -> null
            // A route cached before routes kept their checksum is read again once.
            !cached.getBoolean("activity") ->
                cached.optString("sha256").takeIf(String::isNotBlank)?.let { sha -> CatalogRow(null, sha) }
            else ->
                WatchActivityEntry(
                    fileName = file.name,
                    title = cached.optString("title").takeIf(String::isNotBlank),
                    recordedAtEpochMillis = file.lastModified(),
                    distanceMeters = cached.optDouble("distance").takeUnless(Double::isNaN),
                    durationSeconds = cached.optDouble("duration").takeUnless(Double::isNaN),
                    sizeBytes = file.length(),
                    sha256 = cached.getString("sha256"),
                ).let(::CatalogRow)
        }

    @Suppress("TooGenericExceptionCaught")
    private fun read(file: File): CatalogRow {
        val parsed =
            try {
                parseGpxData(file)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.d(TAG, "Skipping unreadable GPX ${file.name}: ${error.javaClass.simpleName}")
                return CatalogRow(null)
            }
        val modified = file.lastModified()
        val size = file.length()
        val entry =
            if (parsed.isActivity) {
                WatchActivityEntry(
                    fileName = file.name,
                    title = normalizeUserFacingGpxText(parsed.title),
                    recordedAtEpochMillis = modified,
                    distanceMeters =
                        (parsed.activitySummary?.distanceMeters ?: parsed.totalDistance).takeIf { it >= 0.0 },
                    durationSeconds =
                        (parsed.activityDurationSec ?: parsed.activitySummary?.durationSeconds)?.takeIf { it >= 0.0 },
                    sizeBytes = size,
                    sha256 = file.sha256Hex(),
                )
            } else {
                null
            }
        val cached =
            JSONObject()
                .put("modified", modified)
                .put("size", size)
                .put("activity", entry != null)
        val routeSha = if (entry == null) file.sha256Hex() else null
        routeSha?.let { cached.put("sha256", it) }
        entry?.let {
            cached
                .put("title", it.title.orEmpty())
                .put("sha256", it.sha256)
            it.distanceMeters?.let { distance -> cached.put("distance", distance) }
            it.durationSeconds?.let { duration -> cached.put("duration", duration) }
        }
        prefs.edit().putString(ENTRY_PREFIX + file.name, cached.toString()).apply()
        return CatalogRow(entry, routeSha)
    }

    private companion object {
        const val TAG = "WatchActivitySync"
        const val PREFS = "watch_activity_phone_sync"
        const val KEY_AUTO_IMPORT = "auto_import"
        const val ENTRY_PREFIX = "entry:"
    }
}
