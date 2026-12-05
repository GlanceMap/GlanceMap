package com.glancemap.glancemapcompanionapp.refuges

import com.glancemap.glancemapcompanionapp.filepicker.PoiAreaMethod
import com.glancemap.glancemapcompanionapp.transfer.PoiImportSource

/** The bbox the import uses: the selected watch map's, or the typed, picked or preset one. */
internal fun resolvePoiImportBbox(
    areaMethod: PoiAreaMethod,
    watchMapBbox: String?,
    bboxInput: String,
): String =
    when (areaMethod) {
        PoiAreaMethod.WATCH_MAP -> watchMapBbox.orEmpty()
        PoiAreaMethod.REFUGES_PRESET,
        PoiAreaMethod.MAP_PICKER,
        PoiAreaMethod.MANUAL_BBOX,
        -> bboxInput.trim()
    }

/** OSM categories are chosen for an OSM import and for a Refuges.info import enriched with OSM. */
internal fun requiresOsmPoiCategorySelection(
    source: PoiImportSource,
    enrichWithOsm: Boolean,
): Boolean =
    source == PoiImportSource.OSM ||
        (source == PoiImportSource.REFUGES && enrichWithOsm)

/** Whether the form has what the chosen source needs: point types, OSM categories and an area. */
internal fun hasPoiImportInputs(
    source: PoiImportSource,
    enrichWithOsm: Boolean,
    selectedRefugesTypeIds: Set<Int>,
    selectedOsmCategoryIds: Set<String>,
    importBbox: String,
): Boolean {
    val requiresRefugesTypeSelection = source == PoiImportSource.REFUGES
    val requiresOsmTypeSelection = requiresOsmPoiCategorySelection(source, enrichWithOsm)
    return (!requiresRefugesTypeSelection || selectedRefugesTypeIds.isNotEmpty()) &&
        (!requiresOsmTypeSelection || selectedOsmCategoryIds.isNotEmpty()) &&
        importBbox.isNotBlank()
}

/** A spinner shows while the importer is still connecting or waiting for the server. */
internal fun showsPoiImportBusySpinner(
    isRunning: Boolean,
    status: String,
): Boolean =
    isRunning &&
        (
            status.contains("Connecting", ignoreCase = true) ||
                status.contains("Waiting", ignoreCase = true)
        )
