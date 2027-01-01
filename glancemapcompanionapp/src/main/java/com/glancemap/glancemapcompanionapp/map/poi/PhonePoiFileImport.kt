package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneFolderSourceDiagnostics
import com.glancemap.glancemapcompanionapp.map.diagnostics.diagnosticSummary
import com.glancemap.glancemapcompanionapp.map.diagnostics.elapsedMillisSince
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.refuges.GpxWaypointPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.RefugesGeoJsonPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.importedPoiFileName
import com.glancemap.glancemapcompanionapp.transfer.readTextWithLimit
import com.glancemap.glancemapcompanionapp.transfer.resolveUriDisplayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** The POI file formats the phone can add from storage. */
internal enum class PhonePoiFileKind { POI, GPX, GEOJSON }

internal data class PhonePoiFileImportResult(
    val fileName: String,
    val pointCount: Int?,
)

/** Picks the format from the name, then from the first bytes for files shared without an extension. */
internal fun phonePoiFileKind(
    displayName: String,
    head: ByteArray,
): PhonePoiFileKind? {
    val name = displayName.lowercase(Locale.ROOT)
    val text = head.decodeToString().trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    return when {
        name.endsWith(".poi") -> PhonePoiFileKind.POI
        name.endsWith(".gpx") -> PhonePoiFileKind.GPX
        name.endsWith(".geojson") || name.endsWith(".json") -> PhonePoiFileKind.GEOJSON
        text.startsWith(SQLITE_HEADER) -> PhonePoiFileKind.POI
        "<gpx" in text -> PhonePoiFileKind.GPX
        text.startsWith("{") -> PhonePoiFileKind.GEOJSON
        else -> null
    }
}

/** `points-refuges.gpx` → `points-refuges.poi`, kept to the characters and names a POI file may have. */
internal fun phonePoiImportFileName(displayName: String): String {
    val base =
        File(displayName)
            .name
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_', '.')
            .ifBlank { "imported-places" }
    return importedPoiFileName("$base.poi")
}

/**
 * Adds a GPX of waypoints (such as a Refuges.info Garmin export), a GeoJSON or a Mapsforge `.poi`
 * file from the phone's storage to the phone's POI files. Re-importing a file replaces it, and its
 * per-category and per-POI switches start again from "shown" because the ids may have changed.
 */
@Suppress("TooGenericExceptionCaught") // Logs any import failure for diagnostics, then rethrows it unchanged.
internal suspend fun importPhonePoiFile(
    context: Context,
    uri: Uri,
): PhonePoiFileImportResult =
    withContext(Dispatchers.IO) {
        val startedAtMs = System.currentTimeMillis()
        var stage = "read_header"
        PhoneFolderSourceDiagnostics.log(POI_DIAGNOSTIC_SOURCE, "import_started", "storage=${phonePoiUriStorage(uri)}")
        try {
            val displayName = resolveUriDisplayName(context, uri)
            val head =
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(SNIFF_BYTES)
                    buffer.copyOf(input.read(buffer).coerceAtLeast(0))
                } ?: error("The file could not be read.")
            stage = "detect_kind"
            val kind = phonePoiFileKind(displayName, head) ?: error("Choose a GPX, GeoJSON or POI file.")
            PhoneFolderSourceDiagnostics.log(
                POI_DIAGNOSTIC_SOURCE,
                "kind_detected",
                "kind=$kind extension=${phonePoiDiagnosticExtension(displayName)} headerBytes=${head.size}",
            )
            stage = "import_${kind.name.lowercase(Locale.ROOT)}"
            phonePoiImportByKind(context, uri, kind, phonePoiImportFileName(displayName)).also { result ->
                PhoneFolderSourceDiagnostics.log(
                    POI_DIAGNOSTIC_SOURCE,
                    "import_completed",
                    "kind=$kind points=${result.pointCount ?: "unknown"} durationMs=${elapsedMillisSince(startedAtMs)}",
                )
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            PhoneFolderSourceDiagnostics.log(
                POI_DIAGNOSTIC_SOURCE,
                "import_failed",
                "stage=$stage ${failure.diagnosticSummary()} durationMs=${elapsedMillisSince(startedAtMs)}",
            )
            throw failure
        }
    }

private suspend fun phonePoiImportByKind(
    context: Context,
    uri: Uri,
    kind: PhonePoiFileKind,
    fileName: String,
): PhonePoiFileImportResult {
    val result =
        when (kind) {
            PhonePoiFileKind.POI -> copyPoiFile(context, uri, fileName)
            PhonePoiFileKind.GPX -> {
                val text = readTextWithLimit(context, uri, MAX_TEXT_IMPORT_BYTES, "GPX")
                val imported =
                    GpxWaypointPoiImporter(context).importGpxAsPoiFile(text, fileName)
                        ?: error("This GPX has no waypoints to add as places.")
                PhonePoiFileImportResult(imported.fileName, imported.pointCount)
            }
            PhonePoiFileKind.GEOJSON -> {
                val text = readTextWithLimit(context, uri, MAX_TEXT_IMPORT_BYTES, "GeoJSON")
                val imported = RefugesGeoJsonPoiImporter(context).importFromGeoJsonText(text, fileName)
                PhonePoiFileImportResult(imported.fileName, imported.pointCount)
            }
        }
    PhoneMapPoiSourceVisibilityPreferences(context).fileImportedAgain(result.fileName)
    return result
}

/** Extension only (never the file name), for diagnostics. */
internal fun phonePoiDiagnosticExtension(displayName: String): String =
    displayName
        .substringAfterLast('.', missingDelimiterValue = "")
        .lowercase(Locale.ROOT)
        .take(MAX_DIAGNOSTIC_EXTENSION_CHARS)
        .ifBlank { "none" }

private fun phonePoiUriStorage(uri: Uri): String =
    if (uri.scheme == "content") {
        "provider:${uri.authority ?: "unknown"}"
    } else {
        uri.scheme ?: "unknown"
    }

/** Imports the chosen file, refreshes the POI sources and says what was added or why it failed. */
internal fun CoroutineScope.launchPhonePoiFileImport(
    context: Context,
    uri: Uri,
    onPoiDataChanged: () -> Unit,
) = launch {
    val message =
        runCatching { phonePoiFileImportMessage(context, importPhonePoiFile(context, uri)) }.getOrElse { failure ->
            if (failure is CancellationException) throw failure
            context.getString(R.string.poi_creation_file_failed, failure.message.orEmpty())
        }
    onPoiDataChanged()
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

internal fun phonePoiFileImportMessage(
    context: Context,
    result: PhonePoiFileImportResult,
): String {
    val name = result.fileName.removeSuffix(".poi")
    return result.pointCount?.let { count ->
        context.resources.getQuantityString(R.plurals.poi_creation_file_imported_count, count, name, count)
    } ?: context.getString(R.string.poi_creation_file_imported, name)
}

private fun copyPoiFile(
    context: Context,
    uri: Uri,
    fileName: String,
): PhonePoiFileImportResult {
    val directory = PhoneOfflineStorage(context).poiDirectory().apply { mkdirs() }
    val staging = File(directory, "$fileName.importing")
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            staging.outputStream().use { output -> input.copyTo(output) }
        } ?: error("The file could not be read.")
        require(isPhoneMapPoiFileValid(staging)) { "This is not a POI file the map can read." }
        val target = File(directory, fileName)
        require(!target.exists() || target.delete()) { "The POI file could not be replaced." }
        require(staging.renameTo(target)) { "The POI file could not be saved." }
    } finally {
        staging.delete()
    }
    return PhonePoiFileImportResult(fileName, null)
}

private const val SQLITE_HEADER = "SQLite format 3"
private const val POI_DIAGNOSTIC_SOURCE = "poi_file"
private const val MAX_DIAGNOSTIC_EXTENSION_CHARS = 8
private const val SNIFF_BYTES = 512
private const val MAX_TEXT_IMPORT_BYTES = 25L * 1024L * 1024L
