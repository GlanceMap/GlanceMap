package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.refuges.defaultOsmPoiCategoryIds
import com.glancemap.glancemapcompanionapp.refuges.normalizeOsmOverpassFileName
import com.glancemap.glancemapcompanionapp.refuges.normalizeOsmPoiCategoryIds
import com.glancemap.trailcore.oam.OamDownloadArea

/** Where a bundle's POI file comes from. */
internal enum class PhoneOfflineBundlePoiSourceKind {
    /** The OpenAndroMaps `<area>-poi.zip`, with every POI of the area. */
    OPEN_ANDRO_MAPS,

    /** A POI file built from OpenStreetMap through Overpass, with only the chosen categories. */
    OSM,
}

/** The bundle's POI choice: OpenAndroMaps, or OpenStreetMap with a set of import categories. */
internal data class PhoneOfflineBundlePoiSource(
    val kind: PhoneOfflineBundlePoiSourceKind,
    val osmCategoryIds: Set<String> = emptySet(),
) {
    val isOsm: Boolean
        get() = kind == PhoneOfflineBundlePoiSourceKind.OSM

    companion object {
        val ALL = PhoneOfflineBundlePoiSource(PhoneOfflineBundlePoiSourceKind.OPEN_ANDRO_MAPS)

        fun osm(categoryIds: Set<String> = defaultOsmPoiCategoryIds()): PhoneOfflineBundlePoiSource {
            val ids = normalizeOsmPoiCategoryIds(categoryIds)
            return PhoneOfflineBundlePoiSource(PhoneOfflineBundlePoiSourceKind.OSM, ids)
        }
    }
}

private const val POI_SOURCE_OAM = "oam"
private const val POI_SOURCE_OSM_PREFIX = "osm:"

/** Stored form: `oam`, or `osm:` followed by the category ids separated by commas. */
internal fun PhoneOfflineBundlePoiSource.encode(): String =
    if (isOsm) {
        POI_SOURCE_OSM_PREFIX + osmCategoryIds.joinToString(",")
    } else {
        POI_SOURCE_OAM
    }

/**
 * Reads a stored POI source. Bundles and recoveries saved before the choice existed have none and read as
 * [PhoneOfflineBundlePoiSource.ALL], as does anything unreadable or an OSM choice with no known category.
 */
internal fun decodePhoneOfflineBundlePoiSource(value: String?): PhoneOfflineBundlePoiSource {
    if (value == null || !value.startsWith(POI_SOURCE_OSM_PREFIX)) return PhoneOfflineBundlePoiSource.ALL
    val categoryIds = value.removePrefix(POI_SOURCE_OSM_PREFIX).split(',').toSet()
    val source = PhoneOfflineBundlePoiSource.osm(categoryIds)
    return if (source.osmCategoryIds.isEmpty()) PhoneOfflineBundlePoiSource.ALL else source
}

/** The POI file an OpenStreetMap choice installs for [area]; it never collides with the OpenAndroMaps file. */
internal fun phoneOfflineBundleOsmPoiFileName(area: OamDownloadArea): String {
    val name = "${area.region}-osm.poi"
    return normalizeOsmOverpassFileName(name)
}

/** The POI choice a run applies: the selection's when it downloads POI, otherwise the one already installed. */
internal fun PhoneOfflineBundleSelection.effectivePoiSource(
    existing: PhoneInstalledBundle?,
): PhoneOfflineBundlePoiSource {
    val installed = existing?.poiSource ?: poiSource
    return if (includePoi) poiSource else installed
}

/**
 * POI files a run may reuse instead of fetching again. A recorded file counts only when it was made from the
 * same choice, so switching source or categories fetches the POI again. With OpenAndroMaps this is the
 * earlier list unchanged, since every bundle saved before the choice existed reads as OpenAndroMaps.
 */
internal fun phoneOfflineBundlePoiCandidates(
    selection: PhoneOfflineBundleSelection,
    existing: PhoneInstalledBundle?,
    recovery: PhoneOfflineBundleRecovery?,
): List<String?> {
    val source = selection.effectivePoiSource(existing)
    val completed = existing?.poiFileName?.takeIf { existing.poiSource == source }
    val recovered = recovery?.poiFileName?.takeIf { recovery.poiSource == source }
    return if (source.isOsm) {
        listOf(completed, recovered)
    } else {
        phoneOfflineBundlePoiCandidateFileNames(selection.area, completed, recovered)
    }
}

/** What the bundle record keeps about its POI after a run. */
internal data class PhoneOfflineBundlePoiRecord(
    val source: PhoneOfflineBundlePoiSource,
    val fetchedAtMillis: Long?,
)

/**
 * The record after a run: a run without POI keeps the installed choice; a run with POI stores its own. Only an
 * OpenStreetMap file has a fetch time: now when it was built, else the earlier time, else the file's date.
 */
internal fun phoneOfflineBundlePoiRecord(
    selection: PhoneOfflineBundleSelection,
    existing: PhoneInstalledBundle?,
    installed: PhoneOfflineInstalledPoi?,
    nowMillis: Long,
    fileModifiedMillis: (String) -> Long,
): PhoneOfflineBundlePoiRecord {
    if (!selection.includePoi || installed == null) {
        return PhoneOfflineBundlePoiRecord(
            existing?.poiSource ?: PhoneOfflineBundlePoiSource.ALL,
            existing?.poiFetchedAtMillis,
        )
    }
    val source = selection.poiSource
    val fetchedAt =
        when {
            !source.isOsm -> null
            !installed.reusedExisting -> nowMillis
            else ->
                existing?.poiFetchedAtMillis?.takeIf { existing.poiSource == source }
                    ?: fileModifiedMillis(installed.fileName).takeIf { it > 0L }
        }
    return PhoneOfflineBundlePoiRecord(source, fetchedAt)
}
