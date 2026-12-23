@file:Suppress("TooManyFunctions") // Bundle persistence and refresh metadata live with the bundle model.

package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import com.glancemap.glancemapcompanionapp.map.offline.isPhoneOfflineMapFileName
import com.glancemap.glancemapcompanionapp.map.phoneLocalMapArea
import com.glancemap.trailcore.dem.HgtResolution
import com.glancemap.trailcore.dem.MAPTERHORN_FINE_ZOOM
import com.glancemap.trailcore.oam.OamDownloadArea
import com.glancemap.trailcore.oam.OamDownloadCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.Locale

private const val MAPTERHORN_HGT_RECORD_URL = "https://tiles.mapterhorn.com/glancemap-hgt"

/**
 * The two offline elevation sizes. Both are built from Mapterhorn tiles on the phone (Standard: 3″ from zoom 10,
 * Detailed: 1″ from zoom 11). The ids, file names and folders are those of the former dem3 and Skadi downloads, so
 * saved choices, bundle records, existing files and the watch transfer keep working.
 */
internal enum class PhoneOfflineDemSource(
    val id: String,
    val label: String,
    val shortLabel: String,
    val detailLabel: String,
    /** The HGT grid built from the downloaded tiles; Fine also writes the Standard file from its finer tiles. */
    val resolution: HgtResolution,
    private val fileExtension: String,
) {
    STANDARD(
        id = "mapsforge_dem3",
        label = "Standard terrain",
        shortLabel = "Standard",
        detailLabel = "Smaller files, good for most maps",
        resolution = HgtResolution.STANDARD,
        fileExtension = ".hgt.zip",
    ),
    DETAILED(
        id = "mapzen_skadi_1s",
        label = "Detailed terrain",
        shortLabel = "Detailed",
        detailLabel = "Sharper hills, much larger files",
        resolution = HgtResolution.DETAILED,
        fileExtension = ".hgt.gz",
    ),

    /**
     * Phone only: Mapterhorn's zoom-12 tiles kept as they are in one MBTiles file per 1° tile (`N45E006.mbtiles`).
     * Mapsforge hill shading and the watch read HGT only, so the build also writes the Standard file when it is
     * missing; transfers to the watch never send `.mbtiles`.
     */
    FINE(
        id = "mapterhorn_fine",
        label = "Fine terrain",
        shortLabel = "Fine",
        detailLabel = "Finest relief, phone only",
        resolution = HgtResolution.STANDARD,
        fileExtension = ".mbtiles",
    ),
    ;

    fun remoteFileName(tileId: String): String = tileId.uppercase(Locale.ROOT) + fileExtension

    /** The Mapterhorn zoom downloaded. */
    val mapterhornZoom: Int
        get() = if (this == FINE) MAPTERHORN_FINE_ZOOM else resolution.mapterhornZoom

    /** Fine keeps Mapterhorn's tiles, so its build also writes the Standard HGT file that hill shading reads. */
    val writesStandardToo: Boolean
        get() = this == FINE

    /**
     * Names the file in download records. It is not fetched: the file is built from many Mapterhorn tiles, and
     * "Check for updates" reads the file's own source marker instead of asking a server.
     */
    fun remoteUrl(tileId: String): String {
        val safeTileId = tileId.uppercase(Locale.ROOT)
        return "$MAPTERHORN_HGT_RECORD_URL/z$mapterhornZoom/${safeTileId.substring(0, 3)}/" +
            remoteFileName(safeTileId)
    }

    companion object {
        val DEFAULT = STANDARD

        fun fromId(id: String?): PhoneOfflineDemSource = entries.firstOrNull { source -> source.id == id } ?: DEFAULT
    }
}

/** The phone bundle combines an OAM map/POI database with optional routing and elevation data. */
internal data class PhoneOfflineBundleSelection(
    val area: OamDownloadArea,
    val includeMap: Boolean = true,
    val includePoi: Boolean = true,
    val includeRouting: Boolean = true,
    val includeDem: Boolean = true,
    val demSource: PhoneOfflineDemSource = PhoneOfflineDemSource.DEFAULT,
    val includeRefugesInfo: Boolean = false,
    val localMapFileName: String? = null,
    val poiSource: PhoneOfflineBundlePoiSource = PhoneOfflineBundlePoiSource.ALL,
) {
    val canDownload: Boolean
        get() = includeMap || includePoi || includeRouting || includeDem || includeRefugesInfo

    fun label(): String =
        listOfNotNull(
            "Map".takeIf { includeMap },
            "POI".takeIf { includePoi },
            "Routing".takeIf { includeRouting },
            "${demSource.shortLabel} elevation".takeIf { includeDem },
            "Refuges.info".takeIf { includeRefugesInfo },
        ).joinToString(" + ").ifBlank { "Nothing selected" }
}

/** Lightweight file metadata persisted with a completed bundle for recovery diagnostics. */
internal data class PhoneOfflineFileIntegrity(
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
)

internal data class PhoneOfflineRemoteFileMetadata(
    val url: String,
    val fileName: String,
    val entityTag: String?,
    val lastModifiedMillis: Long?,
    val contentLengthBytes: Long?,
    val httpStatusCode: Int? = null,
)

/** Metadata for files installed by the phone bundle flow, including remote update state. */
internal data class PhoneInstalledBundle(
    val areaId: String,
    val areaLabel: String,
    val mapFileName: String,
    val poiFileName: String,
    val refugesInfoFileName: String? = null,
    val routingFileNames: List<String> = emptyList(),
    val downloadedRoutingFileNames: List<String> = emptyList(),
    val demSource: PhoneOfflineDemSource = PhoneOfflineDemSource.DEFAULT,
    val demTileIds: List<String> = emptyList(),
    val installedAtMillis: Long,
    val downloadedDemTileIds: List<String> = emptyList(),
    val integrity: List<PhoneOfflineFileIntegrity> = emptyList(),
    val remoteFiles: List<PhoneOfflineRemoteFileMetadata> = emptyList(),
    val unavailableRoutingFileNames: List<String> = emptyList(),
    val unavailableDemTileIds: List<String> = emptyList(),
    val poiSource: PhoneOfflineBundlePoiSource = PhoneOfflineBundlePoiSource.ALL,
    /** When an OpenStreetMap POI file was last built; null for OpenAndroMaps. */
    val poiFetchedAtMillis: Long? = null,
)

internal enum class PhoneOfflineBundleUpdateStatus {
    REPAIR_NEEDED,
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    UNKNOWN,
}

internal data class PhoneOfflineBundleUpdateCheck(
    val bundle: PhoneInstalledBundle,
    val status: PhoneOfflineBundleUpdateStatus,
    val checkedFileCount: Int,
    val changedFileNames: List<String> = emptyList(),
    val repairFileNames: List<String> = emptyList(),
    val unknownFileNames: List<String> = emptyList(),
)

internal data class PhoneOfflineBundleRefreshForces(
    val forceMap: Boolean = false,
    val forcePoi: Boolean = false,
    val forceRefugesInfo: Boolean = false,
    val forceRouting: Boolean = false,
    val forceDemTileIds: Set<String> = emptySet(),
    /** Asks again for routing and elevation files the servers did not have on earlier runs. */
    val retryUnavailable: Boolean = false,
    /** Routing files to download again one by one; [forceRouting] downloads every routing file again. */
    val forceRoutingFileNames: Set<String> = emptySet(),
)

internal fun PhoneOfflineBundleUpdateCheck.refreshForces(area: OamDownloadArea): PhoneOfflineBundleRefreshForces {
    val changedNames = (changedFileNames + repairFileNames).map { File(it).name }.toSet()
    val forceUnknown = status == PhoneOfflineBundleUpdateStatus.UNKNOWN
    return PhoneOfflineBundleRefreshForces(
        forceMap = forceUnknown || phoneOfflineRemoteFileName(area.mapZipUrl) in changedNames,
        // An OpenStreetMap POI has no server date to compare: updating the bundle always builds it again.
        forcePoi =
            bundle.poiSource.isOsm || forceUnknown || phoneOfflineRemoteFileName(area.poiZipUrl) in changedNames,
        forceRefugesInfo =
            forceUnknown || bundle.refugesInfoFileName?.let { File(it).name in changedNames } == true,
        forceRouting = forceUnknown || bundle.routingFileNames.any { File(it).name in changedNames },
        forceDemTileIds =
            if (forceUnknown) {
                bundle.demTileIds.map { it.uppercase(Locale.ROOT) }.toSet()
            } else {
                bundle.demTileIds
                    .map { it.uppercase(Locale.ROOT) }
                    .filter { bundle.demSource.remoteFileName(it) in changedNames }
                    .toSet()
            },
    )
}

internal fun phoneOfflineRemoteFileName(url: String): String =
    runCatching { File(URI(url).path).name }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: url.substringAfterLast('/').ifBlank { "download" }

internal enum class PhoneOfflineRemoteMetadataComparison {
    SAME,
    CHANGED,
    UNKNOWN,
}

@Suppress("CyclomaticComplexMethod") // Compares the three optional HTTP validators in priority order.
internal fun PhoneOfflineRemoteFileMetadata.compareWith(
    other: PhoneOfflineRemoteFileMetadata,
): PhoneOfflineRemoteMetadataComparison {
    val entityTagMatches = entityTag.matchesWhenBothPresent(other.entityTag)
    val lastModifiedMatches = lastModifiedMillis.matchesWhenBothPresent(other.lastModifiedMillis)
    val contentLengthMatches = contentLengthBytes.matchesWhenBothPresent(other.contentLengthBytes)
    return when {
        url != other.url -> PhoneOfflineRemoteMetadataComparison.CHANGED
        httpStatusCode == 404 || other.httpStatusCode == 404 ->
            if (httpStatusCode == 404 && other.httpStatusCode == 404) {
                PhoneOfflineRemoteMetadataComparison.SAME
            } else {
                PhoneOfflineRemoteMetadataComparison.CHANGED
            }
        entityTagMatches == false || lastModifiedMatches == false ->
            PhoneOfflineRemoteMetadataComparison.CHANGED
        contentLengthMatches == false -> PhoneOfflineRemoteMetadataComparison.CHANGED
        entityTagMatches == true || lastModifiedMatches == true -> PhoneOfflineRemoteMetadataComparison.SAME
        contentLengthMatches == true -> PhoneOfflineRemoteMetadataComparison.SAME
        else -> PhoneOfflineRemoteMetadataComparison.UNKNOWN
    }
}

private fun <T : Any> T?.matchesWhenBothPresent(other: T?): Boolean? = this?.let { value -> other?.let { value == it } }

internal fun PhoneOfflineRemoteFileMetadata.isComparable(): Boolean =
    httpStatusCode != null ||
        entityTag != null ||
        lastModifiedMillis != null ||
        contentLengthBytes != null

/** State kept while a bundle is incomplete so the next download can repair it. */
internal data class PhoneOfflineBundleRecovery(
    val areaId: String,
    val areaLabel: String,
    val includeMap: Boolean,
    val includePoi: Boolean,
    val includeRouting: Boolean,
    val includeDem: Boolean,
    val includeRefugesInfo: Boolean,
    val demSource: PhoneOfflineDemSource,
    val phase: PhoneOfflineBundlePhase,
    val mapFileName: String? = null,
    val poiFileName: String? = null,
    val refugesInfoFileName: String? = null,
    val routingFileNames: List<String> = emptyList(),
    val downloadedRoutingFileNames: List<String> = emptyList(),
    val demTileIds: List<String> = emptyList(),
    val downloadedDemTileIds: List<String> = emptyList(),
    val detail: String = "",
    val failure: PhoneOfflineBundleFailure? = null,
    val failureComponent: PhoneOfflineBundleComponent? = null,
    val failureFileName: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val unavailableRoutingFileNames: List<String> = emptyList(),
    val unavailableDemTileIds: List<String> = emptyList(),
    val poiSource: PhoneOfflineBundlePoiSource = PhoneOfflineBundlePoiSource.ALL,
)

internal enum class PhoneOfflineBundlePhase {
    DOWNLOADING_MAP,
    INSTALLING_MAP,
    DOWNLOADING_POI,
    INSTALLING_POI,
    DOWNLOADING_ROUTING,
    DOWNLOADING_DEM,
    DOWNLOADING_REFUGES,
}

internal data class PhoneOfflineBundleProgress(
    val phase: PhoneOfflineBundlePhase,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = null,
    val detail: String = "",
    val percent: Int? = null,
    /** Only files already on the phone are being looked at; nothing is downloaded. */
    val checking: Boolean = false,
)

internal enum class PhoneOfflineBundleFailure {
    NETWORK,
    HTTP,
    STORAGE,
    ARCHIVE,
    INVALID_MAP,
    INVALID_POI,
    INVALID_REFUGES_INFO,
    CANCELLED,
}

/** User-safe context for the asset that failed; diagnostics retain the complete technical error. */
internal data class PhoneOfflineBundleFailureContext(
    val phase: PhoneOfflineBundlePhase,
    val component: PhoneOfflineBundleComponent,
    val fileName: String? = null,
    val detail: String = "",
)

internal enum class PhoneOfflineBundleComponent {
    MAP,
    POI,
    ROUTING,
    DEM,
    REFUGES_INFO,
}

internal enum class PhoneOfflineBundleOperationStatus {
    RUNNING,
    PAUSED,
}

/** Persisted operation plan used by the foreground bundle service. */
internal data class PhoneOfflineBundleOperation(
    val selections: List<PhoneOfflineBundleSelection>,
    val refreshForces: List<PhoneOfflineBundleRefreshForces> = emptyList(),
    val nextSelectionIndex: Int = 0,
    val status: PhoneOfflineBundleOperationStatus = PhoneOfflineBundleOperationStatus.RUNNING,
) {
    fun forcesFor(
        index: Int,
    ): PhoneOfflineBundleRefreshForces = refreshForces.getOrNull(index) ?: PhoneOfflineBundleRefreshForces()

    fun withUpdatedCurrentSelection(selection: PhoneOfflineBundleSelection): PhoneOfflineBundleOperation {
        if (status != PhoneOfflineBundleOperationStatus.PAUSED ||
            selections.getOrNull(nextSelectionIndex)?.area?.id != selection.area.id
        ) {
            return this
        }
        return copy(
            selections =
                selections.mapIndexed { index, item ->
                    if (index ==
                        nextSelectionIndex
                    ) {
                        selection
                    } else {
                        item
                    }
                },
        )
    }
}

internal class PhoneOfflineBundleOperationStore(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): PhoneOfflineBundleOperation? {
        val encoded = preferences.getString(KEY_OPERATION, null) ?: return null
        return runCatching {
            val root = JSONObject(encoded)
            val status =
                PhoneOfflineBundleOperationStatus.valueOf(
                    root.optString("status", PhoneOfflineBundleOperationStatus.RUNNING.name),
                )
            val selectionsJson = root.optJSONArray("selections") ?: return@runCatching null
            val entries =
                buildList {
                    for (index in 0 until selectionsJson.length()) {
                        val value = selectionsJson.optJSONObject(index)
                        selectionFromJson(value)?.let { selection ->
                            add(selection to refreshForcesFromJson(value))
                        }
                    }
                }
            if (entries.isEmpty()) {
                null
            } else {
                PhoneOfflineBundleOperation(
                    selections = entries.map { entry -> entry.first },
                    refreshForces = entries.map { entry -> entry.second },
                    nextSelectionIndex =
                        root.optInt("next_selection_index", 0).coerceIn(0, entries.size),
                    status = status,
                )
            }
        }.getOrNull()
    }

    fun save(operation: PhoneOfflineBundleOperation) {
        val root =
            JSONObject().apply {
                put("status", operation.status.name)
                put("next_selection_index", operation.nextSelectionIndex.coerceAtLeast(0))
                put(
                    "selections",
                    JSONArray().apply {
                        operation.selections.forEachIndexed { index, selection ->
                            put(selection.toJson(operation.forcesFor(index)))
                        }
                    },
                )
            }
        preferences.edit().putString(KEY_OPERATION, root.toString()).commit()
    }

    fun clear() {
        preferences.edit().remove(KEY_OPERATION).commit()
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    private fun selectionFromJson(value: JSONObject?): PhoneOfflineBundleSelection? {
        value ?: return null
        val areaId = value.optString("area_id").takeIf(String::isNotBlank) ?: return null
        val localMapFileName =
            value.optString("local_map_filename").takeIf { name ->
                name.isNotBlank() && name == File(name).name && isPhoneOfflineMapFileName(name)
            }
        val area =
            OamDownloadCatalog.areas.firstOrNull { it.id == areaId }
                ?: localMapFileName
                    ?.takeIf { areaId.matches(Regex("local-map-[0-9a-f]{64}")) }
                    ?.let { phoneLocalMapArea(areaId, it) }
                ?: return null
        return PhoneOfflineBundleSelection(
            area = area,
            includeMap = value.optBoolean("include_map", true),
            includePoi = value.optBoolean("include_poi", true),
            includeRouting = value.optBoolean("include_routing", true),
            includeDem = value.optBoolean("include_dem", true),
            demSource = PhoneOfflineDemSource.fromId(value.optString("dem_source")),
            includeRefugesInfo = value.optBoolean("include_refuges_info", false),
            localMapFileName = localMapFileName,
            poiSource = decodePhoneOfflineBundlePoiSource(value.optString("poi_source").takeIf(String::isNotBlank)),
        )
    }

    private fun refreshForcesFromJson(value: JSONObject?): PhoneOfflineBundleRefreshForces {
        value ?: return PhoneOfflineBundleRefreshForces()
        return PhoneOfflineBundleRefreshForces(
            forceMap = value.optBoolean("force_map", false),
            forcePoi = value.optBoolean("force_poi", false),
            forceRefugesInfo = value.optBoolean("force_refuges_info", false),
            forceRouting = value.optBoolean("force_routing", false),
            forceDemTileIds =
                value
                    .optJSONArray("force_dem_tiles")
                    ?.let { tiles ->
                        buildSet {
                            for (index in 0 until tiles.length()) {
                                tiles.optString(index).takeIf(String::isNotBlank)?.let(::add)
                            }
                        }
                    }.orEmpty(),
            retryUnavailable = value.optBoolean("retry_unavailable", false),
            forceRoutingFileNames =
                value
                    .optJSONArray("force_routing_files")
                    ?.let { files ->
                        buildSet {
                            for (index in 0 until files.length()) {
                                files.optString(index).takeIf(String::isNotBlank)?.let(::add)
                            }
                        }
                    }.orEmpty(),
        )
    }

    private fun PhoneOfflineBundleSelection.toJson(forces: PhoneOfflineBundleRefreshForces): JSONObject =
        JSONObject().apply {
            put("area_id", area.id)
            put("include_map", includeMap)
            put("include_poi", includePoi)
            put("include_routing", includeRouting)
            put("include_dem", includeDem)
            put("dem_source", demSource.id)
            put("include_refuges_info", includeRefugesInfo)
            localMapFileName?.let { put("local_map_filename", it) }
            put("poi_source", poiSource.encode())
            put("force_map", forces.forceMap)
            put("force_poi", forces.forcePoi)
            put("force_refuges_info", forces.forceRefugesInfo)
            put("force_routing", forces.forceRouting)
            put("force_dem_tiles", JSONArray().apply { forces.forceDemTileIds.forEach(::put) })
            put("force_routing_files", JSONArray().apply { forces.forceRoutingFileNames.forEach(::put) })
            put("retry_unavailable", forces.retryUnavailable)
        }

    private companion object {
        const val PREFERENCES_NAME = "phone_oam_download_operation"
        const val KEY_OPERATION = "operation"
    }
}

internal enum class PhoneOfflineBundleStatus {
    COMPLETE,
    PARTIAL,
    RECOVERY_NEEDED,
    NOT_INSTALLED,
}

internal data class PhoneOfflineBundleHealth(
    val status: PhoneOfflineBundleStatus,
    val expectedFileNames: List<String> = emptyList(),
    val availableFileNames: List<String> = emptyList(),
    val missingFileNames: List<String> = emptyList(),
    val unavailableFileNames: List<String> = emptyList(),
    val invalidFileNames: List<String> = emptyList(),
    val integrity: List<PhoneOfflineFileIntegrity> = emptyList(),
    val hasRecovery: Boolean = false,
) {
    val isComplete: Boolean
        get() = status == PhoneOfflineBundleStatus.COMPLETE
}

/** Pure completion calculation shared by the downloader, UI status, and unit tests. */
@Suppress("LongParameterList") // The pure helper keeps the completion inputs explicit and easy to test.
internal fun phoneOfflineBundleHealth(
    hasMap: Boolean,
    hasPoi: Boolean,
    expectsRefugesInfo: Boolean,
    hasRefugesInfo: Boolean,
    expectedRoutingFileNames: List<String>,
    downloadedRoutingFileNames: List<String>,
    expectedDemTileIds: List<String>,
    downloadedDemTileIds: List<String>,
    hasRecovery: Boolean = false,
    unavailableRoutingFileNames: List<String> = emptyList(),
    unavailableDemTileIds: List<String> = emptyList(),
    expectsMap: Boolean = true,
    expectsPoi: Boolean = true,
): PhoneOfflineBundleHealth {
    val expected =
        buildList {
            if (expectsMap) add("map")
            if (expectsPoi) add("poi")
            if (expectsRefugesInfo) add("refuges.info")
            addAll(expectedRoutingFileNames.map { java.io.File(it).name })
            addAll(expectedDemTileIds.map { it.uppercase(Locale.ROOT) })
        }.distinct()
    val available =
        buildList {
            if (hasMap) add("map")
            if (hasPoi) add("poi")
            if (expectsRefugesInfo && hasRefugesInfo) add("refuges.info")
            addAll(downloadedRoutingFileNames.map { java.io.File(it).name })
            addAll(downloadedDemTileIds.map { it.uppercase(Locale.ROOT) })
        }.distinct()
    val unavailable =
        buildList {
            addAll(unavailableRoutingFileNames.map { java.io.File(it).name })
            addAll(unavailableDemTileIds.map { it.uppercase(Locale.ROOT) })
        }.distinct().filter(expected::contains).filterNot(available::contains)
    val missing = expected.filterNot { it in available || it in unavailable }
    val status =
        when {
            hasRecovery -> PhoneOfflineBundleStatus.RECOVERY_NEEDED
            missing.isEmpty() && unavailable.isEmpty() -> PhoneOfflineBundleStatus.COMPLETE
            available.isEmpty() -> PhoneOfflineBundleStatus.NOT_INSTALLED
            else -> PhoneOfflineBundleStatus.PARTIAL
        }
    return PhoneOfflineBundleHealth(
        status = status,
        expectedFileNames = expected,
        availableFileNames = available,
        missingFileNames = missing,
        unavailableFileNames = unavailable,
        hasRecovery = hasRecovery,
    )
}

internal sealed interface PhoneOfflineBundleOutcome {
    data class Success(
        val bundle: PhoneInstalledBundle,
        val reusedMap: Boolean,
        val reusedPoi: Boolean,
    ) : PhoneOfflineBundleOutcome

    data class Failure(
        val reason: PhoneOfflineBundleFailure,
        val context: PhoneOfflineBundleFailureContext? = null,
    ) : PhoneOfflineBundleOutcome
}

internal fun PhoneOfflineDemSource.labelResource(): Int =
    when (this) {
        PhoneOfflineDemSource.STANDARD -> R.string.dem_standard_title
        PhoneOfflineDemSource.DETAILED -> R.string.dem_detailed_title
        PhoneOfflineDemSource.FINE -> R.string.dem_fine_title
    }

internal fun PhoneOfflineDemSource.shortLabelResource(): Int =
    when (this) {
        PhoneOfflineDemSource.STANDARD -> R.string.dem_standard_short
        PhoneOfflineDemSource.DETAILED -> R.string.dem_detailed_short
        PhoneOfflineDemSource.FINE -> R.string.dem_fine_short
    }

internal fun PhoneOfflineDemSource.detailLabelResource(): Int =
    when (this) {
        PhoneOfflineDemSource.STANDARD -> R.string.dem_standard_detail
        PhoneOfflineDemSource.DETAILED -> R.string.dem_detailed_detail
        PhoneOfflineDemSource.FINE -> R.string.dem_fine_detail
    }
