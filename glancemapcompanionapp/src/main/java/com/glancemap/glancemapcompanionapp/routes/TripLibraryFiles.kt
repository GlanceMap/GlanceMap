package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryEntryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.geo.GeoPoint

/** What deleting a trip also deletes; both start unchecked, so the Library keeps its folders by default. */
internal data class TripLibraryDeletion(
    val routeFolder: Boolean = false,
    val poiFolder: Boolean = false,
)

internal data class TripLibraryRemoval(
    val routeIds: Set<String> = emptySet(),
    val poiFileName: String? = null,
    val folderIds: Set<String> = emptySet(),
)

/**
 * Map changes a sync or a trip delete asks for: shown and hidden GPX ids, whether routes changed, and the trip POI
 * files written or deleted, which the map re-reads alone instead of every POI file.
 */
internal data class TripLibraryMapChanges(
    val show: Set<String> = emptySet(),
    val hide: Set<String> = emptySet(),
    val routesChanged: Boolean = false,
    val poiFileNames: Set<String> = emptySet(),
) {
    operator fun plus(other: TripLibraryMapChanges): TripLibraryMapChanges =
        TripLibraryMapChanges(
            show = show + other.show,
            hide = hide + other.hide,
            routesChanged = routesChanged || other.routesChanged,
            poiFileNames = poiFileNames + other.poiFileNames,
        )
}

/**
 * A trip's folders as its delete popup offers them and the Library lists them; a folder the user deleted is
 * not offered.
 */
internal data class TripLibraryFolders(
    val routeFolderName: String? = null,
    val routeFileCount: Int = 0,
    val poiFolderName: String? = null,
    val routeFolderId: String? = null,
    val poiFolderId: String? = null,
    /** The trip's day GPX files, which Plan on map turns on. */
    val dayRouteIds: Set<String> = emptySet(),
    /** The trip's nights POI file, while its folder is still there. */
    val nightsPoiFileName: String? = null,
)

/**
 * The files a trip delete removes. Only checked folders the user still has are deleted, and only the linked
 * files still in them: a file the user moved out of a folder stays.
 */
internal fun tripLibraryRemoval(
    link: TripLibraryLink,
    choice: TripLibraryDeletion,
    organization: PhoneLibraryOrganization,
): TripLibraryRemoval {
    val routeFolder = link.routeFolderId?.takeIf { choice.routeFolder && organization.folder(it) != null }
    val poiFolder = link.poiFolderId?.takeIf { choice.poiFolder && organization.folder(it) != null }
    val routeIds =
        if (routeFolder == null) {
            emptySet()
        } else {
            link.days.values
                .map(TripLibraryDayFile::routeId)
                .filterTo(LinkedHashSet()) { organization.entries[tripRouteKey(it)]?.folderId == routeFolder }
        }
    val poiFile =
        link.poiFileName?.takeIf {
            poiFolder != null && organization.entries[tripPoiKey(it)]?.folderId == poiFolder
        }
    return TripLibraryRemoval(routeIds, poiFile, setOfNotNull(routeFolder, poiFolder))
}

internal fun TripLibraryLink.folders(organization: PhoneLibraryOrganization): TripLibraryFolders {
    val routeFolder = routeFolderId?.let(organization::folder)
    val routeFiles =
        routeFolder?.let { folder ->
            days.values.count { organization.entries[tripRouteKey(it.routeId)]?.folderId == folder.id }
        } ?: 0
    val poiFolder = poiFolderId?.let(organization::folder)
    return TripLibraryFolders(
        routeFolder?.name,
        routeFiles,
        poiFolder?.name,
        routeFolder?.id,
        poiFolder?.id,
        dayRouteIds = days.values.mapTo(LinkedHashSet(), TripLibraryDayFile::routeId),
        nightsPoiFileName = poiFileName?.takeIf { poiFolder != null },
    )
}

/** A night's finish as a POI, named after its overnight stop, or "Night N" when the plan names none. */
internal fun tripNightPoint(
    day: TripPlanDay,
    finish: GeoPoint,
    names: TripLibraryNames,
): PoiSqlitePoint {
    // A moved night awaiting review may no longer be at its old stay, so it shows as a plain night until then.
    val stay = day.takeUnless(TripPlanDay::stopReviewRequired)
    val name = stay?.overnight?.trim()?.takeIf(String::isNotEmpty) ?: names.night(day.dayNumber)
    val tourism =
        when (stay?.overnightType) {
            TripOvernight.REFUGE -> "alpine_hut"
            TripOvernight.CAMPSITE, TripOvernight.BIVOUAC -> "camp_site"
            else -> "information"
        }
    return PoiSqlitePoint(
        lat = finish.latitude,
        lon = finish.longitude,
        categoryName = names.nightsCategory,
        tags = linkedMapOf("name" to name, "tourism" to tourism),
    )
}

internal fun List<PoiSqlitePoint>.tripPoiContentKey(): String {
    val parts = map { "${it.lat},${it.lon},${it.tags["name"]},${it.tags["tourism"]}" }
    return parts.joinToString(";")
}

internal const val TRIP_POI_COMMENT = "Trip nights"
internal const val TRIP_POI_WRITER = "glancemap-phone"

/** The POI file metadata entry holding the id of the trip that wrote the file. */
internal const val TRIP_POI_OWNER_KEY = "glancemap_trip_id"

/**
 * Whether a POI file found under a trip's linked name is the one that trip wrote, judged by the file's own
 * [metadata]. Files written before the owner was stored must be trip nights holding what the link last saved. An
 * interrupted write saved no [contentKey], so there the trip nights mark is enough.
 */
internal fun isTripPoiFile(
    tripId: String,
    contentKey: String?,
    metadata: Map<String, String>,
    fileContentKey: () -> String?,
): Boolean {
    val owner = metadata[TRIP_POI_OWNER_KEY]
    return when {
        owner != null -> owner == tripId
        metadata["comment"] != TRIP_POI_COMMENT || metadata["writer"] != TRIP_POI_WRITER -> false
        else -> contentKey == null || fileContentKey() == contentKey.asStoredPoiText()
    }
}

/** POI files keep each tag on one line, so a stop name with a line break reads back with a space. */
private fun String.asStoredPoiText(): String = replace('\n', ' ').replace('\r', ' ').replace('\u0000', ' ')

/** Full GPX files the map shows again: no remaining trip still cuts its days from them. */
internal fun tripSourcesToShow(
    released: Collection<String>,
    remaining: Collection<TripLibraryLink>,
): Set<String> {
    val stillUsed = remaining.flatMapTo(HashSet(), TripLibraryLink::sourceRouteIds)
    return released.filterTo(LinkedHashSet()) { it !in stillUsed }
}

internal fun tripRouteKey(routeId: String): String = "gpx/$routeId"

internal fun tripPoiKey(fileName: String): String = "poi/$fileName"

/** Files the trip writes sit in its folder as a chosen place, so they never sort into a preset folder. */
internal fun PhoneLibraryOrganization.withTripEntries(
    keys: List<String>,
    folderId: String,
    /** The Hike | Bike of new files that have none yet, by key. */
    activities: Map<String, PhoneLibraryActivity> = emptyMap(),
): PhoneLibraryOrganization =
    copy(
        entries =
            entries +
                keys.map { key ->
                    val entry = entries[key] ?: PhoneLibraryEntryOrganization()
                    val activity = entry.activity ?: activities[key]
                    key to entry.copy(folderId = folderId, folderChosen = true, activity = activity)
                },
    )
