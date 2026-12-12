package com.glancemap.glancemapcompanionapp.refuges

import android.content.Context
import android.net.Uri
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.transfer.PoiImportSource
import com.glancemap.glancemapcompanionapp.transfer.buildOsmEnrichTempFileName
import com.glancemap.glancemapcompanionapp.transfer.queryUriSize
import com.glancemap.glancemapcompanionapp.transfer.readGeoJsonTextWithLimit
import com.glancemap.glancemapcompanionapp.transfer.suggestPoiFileName
import java.io.File

internal typealias PoiImportProgress = (percent: Int, status: String) -> Unit

/** One POI import of a bounding box, from Refuges.info (optionally enriched with OSM) or from OSM alone. */
internal data class PoiBboxImportRequest(
    val bbox: String,
    val fileName: String,
    val source: PoiImportSource,
    val enrichWithOsm: Boolean,
    val refugesTypeIds: Set<Int>,
    val osmCategoryIds: Set<String>,
)

/** The importers, created on first use with the application context and kept for later imports. */
internal class PoiImporters {
    private var refuges: RefugesGeoJsonPoiImporter? = null
    private var osm: OsmOverpassPoiImporter? = null
    private var openBeta: OpenBetaPoiImporter? = null
    private var merger: PoiFileMerger? = null

    fun refuges(context: Context): RefugesGeoJsonPoiImporter =
        refuges
            ?: RefugesGeoJsonPoiImporter(context).also { refuges = it }

    fun osm(context: Context): OsmOverpassPoiImporter = osm ?: OsmOverpassPoiImporter(context).also { osm = it }

    fun openBeta(context: Context): OpenBetaPoiImporter =
        openBeta
            ?: OpenBetaPoiImporter(context).also { openBeta = it }

    fun merger(context: Context): PoiFileMerger = merger ?: PoiFileMerger(context).also { merger = it }

    /** Stops any active network request owned by the importers. */
    fun cancelActiveImport() {
        osm?.cancelActiveImport()
        openBeta?.cancelActiveImport()
    }
}

internal const val MAX_GEOJSON_IMPORT_BYTES = 12L * 1024L * 1024L // 12MB

private val REFUGES_DIRECT_STAGE = 0..85
private val REFUGES_ENRICH_STAGE = 0..55
private val OSM_DIRECT_STAGE = 0..85
private val OSM_ENRICH_STAGE = 60..75

/** Progress range of the Refuges.info step: it leaves room for the OSM step and merge when enriching. */
internal fun refugesImportStage(enrichWithOsm: Boolean): IntRange =
    if (enrichWithOsm) {
        REFUGES_ENRICH_STAGE
    } else {
        REFUGES_DIRECT_STAGE
    }

/** Maps an importer's own 0–100 progress into the `start..end` slice of the overall import. */
internal fun scaleStageProgress(
    percent: Int,
    start: Int,
    end: Int,
): Int {
    val clampedPercent = percent.coerceIn(0, 100)
    val safeStart = start.coerceIn(0, 100)
    val safeEnd = end.coerceIn(safeStart, 100)
    val span = safeEnd - safeStart
    return (safeStart + ((clampedPercent * span) / 100)).coerceIn(safeStart, safeEnd)
}

private fun PoiImportProgress.inStage(stage: IntRange): PoiImportProgress =
    { percent, status ->
        this(scaleStageProgress(percent = percent, start = stage.first, end = stage.last), status)
    }

internal suspend fun importPoiFromBbox(
    context: Context,
    request: PoiBboxImportRequest,
    importers: PoiImporters,
    reportProgress: PoiImportProgress,
): RefugesImportResult =
    when (request.source) {
        PoiImportSource.REFUGES -> importRefugesFromBbox(context, request, importers, reportProgress)
        PoiImportSource.OSM -> importOsmFromBbox(context, request, importers, reportProgress)
        PoiImportSource.OPEN_BETA ->
            importers.openBeta(context.applicationContext).importFromBbox(
                request.bbox,
                request.fileName,
                reportProgress,
            )
    }

private suspend fun importRefugesFromBbox(
    context: Context,
    request: PoiBboxImportRequest,
    importers: PoiImporters,
    reportProgress: PoiImportProgress,
): RefugesImportResult {
    val refugesResult =
        importers.refuges(context.applicationContext).importFromBbox(
            bboxInput = request.bbox,
            fileNameInput = request.fileName,
            typePointIds = request.refugesTypeIds,
            reportProgress = reportProgress.inStage(refugesImportStage(request.enrichWithOsm)),
        )
    return if (!request.enrichWithOsm) {
        refugesResult
    } else {
        enrichRefugesWithOsm(context, request, refugesResult, importers, reportProgress)
    }
}

private suspend fun enrichRefugesWithOsm(
    context: Context,
    request: PoiBboxImportRequest,
    refugesResult: RefugesImportResult,
    importers: PoiImporters,
    reportProgress: PoiImportProgress,
): RefugesImportResult {
    val appContext = context.applicationContext
    reportProgress(60, context.getString(R.string.phone_files_importing_osm_data_for_enrichment))
    val osmTempFileName = buildOsmEnrichTempFileName(refugesResult.fileName)
    val osmResult =
        importers.osm(appContext).importFromBbox(
            bboxInput = request.bbox,
            fileNameInput = osmTempFileName,
            selectedCategoryIds = request.osmCategoryIds,
            reportProgress = reportProgress.inStage(OSM_ENRICH_STAGE),
        )
    reportProgress(80, context.getString(R.string.phone_files_merging_refuges_info_osm))
    val merged =
        importers.merger(appContext).mergeImportedFiles(
            outputFileName = refugesResult.fileName,
            sourceFileNamesInPriorityOrder =
                listOf(
                    refugesResult.fileName,
                    osmResult.fileName,
                ),
            bboxQuery = refugesResult.bbox,
        )
    runCatching {
        File(PhoneOfflineStorage(appContext).poiDirectory(), osmResult.fileName).delete()
    }
    reportProgress(90, context.getString(R.string.phone_files_finalizing_merged_poi))
    return merged
}

private suspend fun importOsmFromBbox(
    context: Context,
    request: PoiBboxImportRequest,
    importers: PoiImporters,
    reportProgress: PoiImportProgress,
): RefugesImportResult {
    reportProgress(
        OSM_DIRECT_STAGE.first,
        context.getString(R.string.phone_files_preparing_openstreetmap_import),
    )
    return importers
        .osm(context.applicationContext)
        .importFromBbox(
            bboxInput = request.bbox,
            fileNameInput = request.fileName,
            selectedCategoryIds = request.osmCategoryIds,
            reportProgress = reportProgress.inStage(OSM_DIRECT_STAGE),
        ).also {
            reportProgress(90, context.getString(R.string.phone_files_finalizing_osm_poi))
        }
}

internal suspend fun importLastRefuges(
    importer: RefugesGeoJsonPoiImporter,
    reportProgress: PoiImportProgress,
): RefugesImportResult = importer.importLast(reportProgress = reportProgress.inStage(REFUGES_DIRECT_STAGE))

internal suspend fun RefugesGeoJsonPoiImporter.importFromMapBounds(
    context: Context,
    mapUri: Uri,
    fileName: String,
    selectedTypeIds: Set<Int>,
    reportProgress: PoiImportProgress,
): RefugesImportResult {
    reportProgress(20, context.getString(R.string.phone_files_reading_map_bounds))
    val bbox =
        MapsforgeMapBoundsParser.readBboxString(
            context = context.applicationContext,
            uri = mapUri,
        )
    reportProgress(35, context.getString(R.string.phone_files_importing_from_refuges_info))
    return this
        .importFromBbox(
            bboxInput = bbox,
            fileNameInput = fileName,
            typePointIds = selectedTypeIds,
        ).also {
            reportProgress(90, context.getString(R.string.phone_files_finalizing_poi))
        }
}

internal suspend fun importRefugesFromGeoJsonUri(
    context: Context,
    importer: RefugesGeoJsonPoiImporter,
    uri: Uri,
    reportProgress: PoiImportProgress,
): RefugesImportResult {
    val appContext = context.applicationContext
    reportProgress(20, context.getString(R.string.phone_files_reading_geojson_file))
    val geoJsonSize = queryUriSize(appContext, uri)
    require(geoJsonSize == null || geoJsonSize <= MAX_GEOJSON_IMPORT_BYTES) {
        context.getString(
            R.string.phone_files_geojson_is_too_large_valuemb_please_use,
            requireNotNull(geoJsonSize) / (1024 * 1024),
        )
    }
    val text = readGeoJsonTextWithLimit(appContext, uri, MAX_GEOJSON_IMPORT_BYTES)
    val poiFileName = suggestPoiFileName(appContext, uri)
    reportProgress(60, context.getString(R.string.phone_files_converting_geojson_to_poi))
    return importer
        .importFromGeoJsonText(
            geoJsonText = text,
            fileNameInput = poiFileName,
        ).also {
            reportProgress(90, context.getString(R.string.phone_files_finalizing_poi))
        }
}
