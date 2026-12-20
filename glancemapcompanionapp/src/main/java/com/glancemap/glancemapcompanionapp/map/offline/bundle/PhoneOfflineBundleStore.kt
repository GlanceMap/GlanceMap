package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Companion-owned persistence for the phone's installed offline bundles. */
@Suppress("TooManyFunctions") // Installed and recovery metadata intentionally share one preference store.
internal class PhoneOfflineBundleStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val preferences =
        appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun list(): List<PhoneInstalledBundle> =
        preferences
            .getStringSet(KEY_AREA_IDS, emptySet())
            .orEmpty()
            .mapNotNull(::read)
            .sortedBy { it.areaLabel.lowercase() }

    fun find(areaId: String): PhoneInstalledBundle? = read(areaId)

    fun upsert(bundle: PhoneInstalledBundle) {
        val areaIds = preferences.getStringSet(KEY_AREA_IDS, emptySet()).orEmpty() + bundle.areaId
        val editor = preferences.edit()
        editor.putStringSet(KEY_AREA_IDS, areaIds)
        editor.putString(key(bundle.areaId, "label"), bundle.areaLabel)
        editor.putString(key(bundle.areaId, "map"), bundle.mapFileName)
        editor.putString(key(bundle.areaId, "poi"), bundle.poiFileName)
        editor.putString(key(bundle.areaId, "refuges_info"), bundle.refugesInfoFileName)
        editor.putString(key(bundle.areaId, "routing"), bundle.routingFileNames.joinToString("\n"))
        editor.putString(
            key(bundle.areaId, "routing_downloaded"),
            bundle.downloadedRoutingFileNames.joinToString("\n"),
        )
        editor.putString(key(bundle.areaId, "dem_source"), bundle.demSource.id)
        editor.putString(key(bundle.areaId, "dem"), bundle.demTileIds.joinToString("\n"))
        editor.putString(
            key(bundle.areaId, "dem_downloaded"),
            bundle.downloadedDemTileIds.joinToString("\n"),
        )
        editor.putString(
            key(bundle.areaId, "routing_unavailable"),
            bundle.unavailableRoutingFileNames.joinToString("\n"),
        )
        editor.putString(
            key(bundle.areaId, "dem_unavailable"),
            bundle.unavailableDemTileIds.joinToString("\n"),
        )
        editor.putString(
            key(bundle.areaId, "integrity"),
            bundle.integrity.joinToString("\n", transform = ::encodeIntegrity),
        )
        editor.putLong(key(bundle.areaId, "installed_at"), bundle.installedAtMillis)
        editor.putString(key(bundle.areaId, "remote_files"), bundle.remoteFiles.toJson())
        editor.putString(key(bundle.areaId, "poi_source"), bundle.poiSource.encode())
        val poiFetchedAt = bundle.poiFetchedAtMillis
        if (poiFetchedAt != null) {
            editor.putLong(key(bundle.areaId, "poi_fetched_at"), poiFetchedAt)
        } else {
            editor.remove(key(bundle.areaId, "poi_fetched_at"))
        }
        editor.apply()
    }

    /** Keeps bundle health metadata in sync when the user renames a visible map or POI source. */
    fun replaceManagedFileName(
        oldFileName: String,
        newFileName: String,
        isMap: Boolean,
    ) {
        val oldSafeName = java.io.File(oldFileName).name
        val newSafeName = java.io.File(newFileName).name
        list().forEach { bundle ->
            val updated =
                if (isMap && bundle.mapFileName == oldSafeName) {
                    bundle.copy(mapFileName = newSafeName)
                } else if (!isMap && bundle.poiFileName == oldSafeName) {
                    bundle.copy(poiFileName = newSafeName)
                } else if (!isMap && bundle.refugesInfoFileName == oldSafeName) {
                    bundle.copy(refugesInfoFileName = newSafeName)
                } else {
                    null
                }
            updated?.let { changed ->
                upsert(changed.copy(integrity = phoneOfflineBundleIntegrity(appContext, changed)))
            }
        }
    }

    fun findRecovery(areaId: String): PhoneOfflineBundleRecovery? = readRecovery(areaId)

    fun recoveries(): List<PhoneOfflineBundleRecovery> =
        preferences
            .getStringSet(KEY_RECOVERY_AREA_IDS, emptySet())
            .orEmpty()
            .mapNotNull(::readRecovery)
            .sortedBy { it.areaLabel.lowercase(Locale.ROOT) }

    fun saveRecovery(recovery: PhoneOfflineBundleRecovery) {
        val areaIds = preferences.getStringSet(KEY_RECOVERY_AREA_IDS, emptySet()).orEmpty() + recovery.areaId
        val editor = preferences.edit()
        editor.putStringSet(KEY_RECOVERY_AREA_IDS, areaIds)
        editor.putString(recoveryKey(recovery.areaId, "label"), recovery.areaLabel)
        editor.putBoolean(recoveryKey(recovery.areaId, "include_map"), recovery.includeMap)
        editor.putBoolean(recoveryKey(recovery.areaId, "include_poi"), recovery.includePoi)
        editor.putBoolean(recoveryKey(recovery.areaId, "include_routing"), recovery.includeRouting)
        editor.putBoolean(recoveryKey(recovery.areaId, "include_dem"), recovery.includeDem)
        editor.putBoolean(recoveryKey(recovery.areaId, "include_refuges"), recovery.includeRefugesInfo)
        editor.putString(recoveryKey(recovery.areaId, "dem_source"), recovery.demSource.id)
        editor.putString(recoveryKey(recovery.areaId, "poi_source"), recovery.poiSource.encode())
        editor.putString(recoveryKey(recovery.areaId, "phase"), recovery.phase.name)
        editor.putString(recoveryKey(recovery.areaId, "map"), recovery.mapFileName)
        editor.putString(recoveryKey(recovery.areaId, "poi"), recovery.poiFileName)
        editor.putString(recoveryKey(recovery.areaId, "refuges_info"), recovery.refugesInfoFileName)
        editor.putString(recoveryKey(recovery.areaId, "routing"), recovery.routingFileNames.joinToString("\n"))
        editor.putString(
            recoveryKey(recovery.areaId, "routing_downloaded"),
            recovery.downloadedRoutingFileNames.joinToString("\n"),
        )
        editor.putString(recoveryKey(recovery.areaId, "dem"), recovery.demTileIds.joinToString("\n"))
        editor.putString(
            recoveryKey(recovery.areaId, "dem_downloaded"),
            recovery.downloadedDemTileIds.joinToString("\n"),
        )
        editor.putString(
            recoveryKey(recovery.areaId, "routing_unavailable"),
            recovery.unavailableRoutingFileNames.joinToString("\n"),
        )
        editor.putString(
            recoveryKey(recovery.areaId, "dem_unavailable"),
            recovery.unavailableDemTileIds.joinToString("\n"),
        )
        editor.putString(recoveryKey(recovery.areaId, "detail"), recovery.detail)
        editor.putString(recoveryKey(recovery.areaId, "failure"), recovery.failure?.name)
        editor.putString(recoveryKey(recovery.areaId, "failure_component"), recovery.failureComponent?.name)
        editor.putString(recoveryKey(recovery.areaId, "failure_file"), recovery.failureFileName)
        editor.putLong(recoveryKey(recovery.areaId, "updated_at"), recovery.updatedAtMillis)
        editor.apply()
    }

    fun clearRecovery(areaId: String) {
        val areaIds = preferences.getStringSet(KEY_RECOVERY_AREA_IDS, emptySet()).orEmpty() - areaId
        preferences
            .edit()
            .putStringSet(KEY_RECOVERY_AREA_IDS, areaIds)
            .remove(recoveryKey(areaId, "label"))
            .remove(recoveryKey(areaId, "include_map"))
            .remove(recoveryKey(areaId, "include_poi"))
            .remove(recoveryKey(areaId, "include_routing"))
            .remove(recoveryKey(areaId, "include_dem"))
            .remove(recoveryKey(areaId, "include_refuges"))
            .remove(recoveryKey(areaId, "dem_source"))
            .remove(recoveryKey(areaId, "poi_source"))
            .remove(recoveryKey(areaId, "phase"))
            .remove(recoveryKey(areaId, "map"))
            .remove(recoveryKey(areaId, "poi"))
            .remove(recoveryKey(areaId, "refuges_info"))
            .remove(recoveryKey(areaId, "routing"))
            .remove(recoveryKey(areaId, "routing_downloaded"))
            .remove(recoveryKey(areaId, "dem"))
            .remove(recoveryKey(areaId, "dem_downloaded"))
            .remove(recoveryKey(areaId, "routing_unavailable"))
            .remove(recoveryKey(areaId, "dem_unavailable"))
            .remove(recoveryKey(areaId, "detail"))
            .remove(recoveryKey(areaId, "failure"))
            .remove(recoveryKey(areaId, "failure_component"))
            .remove(recoveryKey(areaId, "failure_file"))
            .remove(recoveryKey(areaId, "updated_at"))
            .apply()
    }

    private fun read(areaId: String): PhoneInstalledBundle? {
        val areaLabel = preferences.getString(key(areaId, "label"), null)
        val mapFileName = preferences.getString(key(areaId, "map"), null)
        val poiFileName = preferences.getString(key(areaId, "poi"), null)
        return if (areaLabel == null || mapFileName == null || poiFileName == null) {
            null
        } else {
            val routingFileNames = preferences.getString(key(areaId, "routing"), null).toFileNames(".rd5")
            val demTileIds = preferences.getString(key(areaId, "dem"), null).toTileIds()
            PhoneInstalledBundle(
                areaId = areaId,
                areaLabel = areaLabel,
                mapFileName = mapFileName,
                poiFileName = poiFileName,
                refugesInfoFileName = preferences.getString(key(areaId, "refuges_info"), null)?.safePoiFileName(),
                routingFileNames = routingFileNames,
                downloadedRoutingFileNames =
                    preferences.getString(key(areaId, "routing_downloaded"), null)?.toFileNames(".rd5")
                        ?: routingFileNames,
                demSource = PhoneOfflineDemSource.fromId(preferences.getString(key(areaId, "dem_source"), null)),
                demTileIds = demTileIds,
                downloadedDemTileIds =
                    preferences.getString(key(areaId, "dem_downloaded"), null)?.toTileIds()
                        ?: demTileIds,
                installedAtMillis = preferences.getLong(key(areaId, "installed_at"), 0L),
                integrity = preferences.getString(key(areaId, "integrity"), null).toIntegrity(),
                remoteFiles = preferences.getString(key(areaId, "remote_files"), null).toRemoteFileMetadata(),
                unavailableRoutingFileNames =
                    preferences.getString(key(areaId, "routing_unavailable"), null).toFileNames(".rd5"),
                unavailableDemTileIds =
                    preferences.getString(key(areaId, "dem_unavailable"), null).toTileIds(),
                poiSource = decodePhoneOfflineBundlePoiSource(preferences.getString(key(areaId, "poi_source"), null)),
                poiFetchedAtMillis =
                    preferences.getLong(key(areaId, "poi_fetched_at"), 0L).takeIf { it > 0L },
            )
        }
    }

    @Suppress("ReturnCount") // Invalid persisted phase data is rejected at the persistence boundary.
    private fun readRecovery(areaId: String): PhoneOfflineBundleRecovery? {
        val label = preferences.getString(recoveryKey(areaId, "label"), null) ?: return null
        val phase =
            preferences
                .getString(recoveryKey(areaId, "phase"), null)
                ?.let { value -> runCatching { PhoneOfflineBundlePhase.valueOf(value) }.getOrNull() }
                ?: return null
        return PhoneOfflineBundleRecovery(
            areaId = areaId,
            areaLabel = label,
            includeMap = preferences.getBoolean(recoveryKey(areaId, "include_map"), true),
            includePoi = preferences.getBoolean(recoveryKey(areaId, "include_poi"), true),
            includeRouting = preferences.getBoolean(recoveryKey(areaId, "include_routing"), false),
            includeDem = preferences.getBoolean(recoveryKey(areaId, "include_dem"), false),
            includeRefugesInfo = preferences.getBoolean(recoveryKey(areaId, "include_refuges"), false),
            demSource = PhoneOfflineDemSource.fromId(preferences.getString(recoveryKey(areaId, "dem_source"), null)),
            poiSource =
                decodePhoneOfflineBundlePoiSource(preferences.getString(recoveryKey(areaId, "poi_source"), null)),
            phase = phase,
            mapFileName = preferences.getString(recoveryKey(areaId, "map"), null)?.safeMapFileName(),
            poiFileName = preferences.getString(recoveryKey(areaId, "poi"), null)?.safePoiFileName(),
            refugesInfoFileName = preferences.getString(recoveryKey(areaId, "refuges_info"), null)?.safePoiFileName(),
            routingFileNames = preferences.getString(recoveryKey(areaId, "routing"), null).toFileNames(".rd5"),
            downloadedRoutingFileNames =
                preferences
                    .getString(recoveryKey(areaId, "routing_downloaded"), null)
                    .toFileNames(".rd5"),
            demTileIds = preferences.getString(recoveryKey(areaId, "dem"), null).toTileIds(),
            downloadedDemTileIds = preferences.getString(recoveryKey(areaId, "dem_downloaded"), null).toTileIds(),
            unavailableRoutingFileNames =
                preferences.getString(recoveryKey(areaId, "routing_unavailable"), null).toFileNames(".rd5"),
            unavailableDemTileIds =
                preferences.getString(recoveryKey(areaId, "dem_unavailable"), null).toTileIds(),
            detail = preferences.getString(recoveryKey(areaId, "detail"), "").orEmpty(),
            failure =
                preferences
                    .getString(recoveryKey(areaId, "failure"), null)
                    ?.let { value -> runCatching { PhoneOfflineBundleFailure.valueOf(value) }.getOrNull() },
            failureComponent =
                preferences
                    .getString(recoveryKey(areaId, "failure_component"), null)
                    ?.let { value -> runCatching { PhoneOfflineBundleComponent.valueOf(value) }.getOrNull() },
            failureFileName =
                preferences
                    .getString(recoveryKey(areaId, "failure_file"), null)
                    ?.let { value -> File(value).name.takeIf(String::isNotBlank) },
            updatedAtMillis = preferences.getLong(recoveryKey(areaId, "updated_at"), 0L),
        )
    }

    private fun key(
        areaId: String,
        suffix: String,
    ): String = "$areaId.$suffix"

    private fun recoveryKey(
        areaId: String,
        suffix: String,
    ): String = "recovery.$areaId.$suffix"

    private companion object {
        const val PREFERENCES_NAME = "phone_oam_bundles"
        const val KEY_AREA_IDS = "area_ids"
        const val KEY_RECOVERY_AREA_IDS = "recovery_area_ids"
    }
}

private fun String?.toRemoteFileMetadata(): List<PhoneOfflineRemoteFileMetadata> =
    runCatching {
        if (isNullOrBlank()) return@runCatching emptyList()
        val array = org.json.JSONArray(this)
        buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let { objectValue ->
                    val url = objectValue.optString("url").takeIf(String::isNotBlank) ?: return@let
                    val fileName = objectValue.optString("fileName").takeIf(String::isNotBlank) ?: return@let
                    add(
                        PhoneOfflineRemoteFileMetadata(
                            url = url,
                            fileName = fileName,
                            entityTag = objectValue.optString("entityTag").takeIf(String::isNotBlank),
                            lastModifiedMillis = objectValue.optLongOrNull("lastModifiedMillis"),
                            contentLengthBytes = objectValue.optLongOrNull("contentLengthBytes"),
                            httpStatusCode = objectValue.optIntOrNull("httpStatusCode"),
                        ),
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

private fun List<PhoneOfflineRemoteFileMetadata>.toJson(): String {
    val array = org.json.JSONArray()
    forEach { file ->
        array.put(
            org.json
                .JSONObject()
                .put("url", file.url)
                .put("fileName", file.fileName)
                .put("entityTag", file.entityTag)
                .put("lastModifiedMillis", file.lastModifiedMillis)
                .put("contentLengthBytes", file.contentLengthBytes)
                .put("httpStatusCode", file.httpStatusCode),
        )
    }
    return array.toString()
}

private fun org.json.JSONObject.optLongOrNull(name: String): Long? =
    if (has(name) && !isNull(name)) {
        optLong(name).takeIf { it >= 0L }
    } else {
        null
    }

private fun org.json.JSONObject.optIntOrNull(name: String): Int? =
    if (has(name) && !isNull(name)) {
        optInt(name).takeIf { it > 0 }
    } else {
        null
    }

private fun encodeIntegrity(integrity: PhoneOfflineFileIntegrity): String {
    val fields = listOf(integrity.fileName, integrity.sizeBytes, integrity.lastModifiedMillis)
    return fields.joinToString("|")
}

private fun String?.toIntegrity(): List<PhoneOfflineFileIntegrity> =
    this
        ?.lineSequence()
        ?.mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size != 3) return@mapNotNull null
            val size = parts[1].toLongOrNull() ?: return@mapNotNull null
            val modified = parts[2].toLongOrNull() ?: return@mapNotNull null
            PhoneOfflineFileIntegrity(parts[0].trim(), size, modified)
        }?.distinctBy { it.fileName }
        ?.toList()
        .orEmpty()

private fun String.safeMapFileName(): String? =
    java.io
        .File(this)
        .name
        .takeIf { it.endsWith(".map", ignoreCase = true) }

private fun String.safePoiFileName(): String? =
    java.io
        .File(this)
        .name
        .takeIf { it.endsWith(".poi", ignoreCase = true) }

private fun String?.toFileNames(extension: String): List<String> =
    this
        ?.lineSequence()
        ?.map { line -> line.trim() }
        ?.filter { line -> line.endsWith(extension, ignoreCase = true) }
        ?.map { line -> java.io.File(line).name }
        ?.distinct()
        ?.toList()
        .orEmpty()

private fun String?.toTileIds(): List<String> =
    this
        ?.lineSequence()
        ?.map { line -> line.trim().uppercase(Locale.ROOT) }
        ?.filter { line -> line.matches(Regex("[NS]\\d{2}[EW]\\d{3}")) }
        ?.distinct()
        ?.toList()
        .orEmpty()
