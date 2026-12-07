package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryEntryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.geo.GeoPoint

/** What deleting a mission also deletes; both start unchecked, so the Library keeps its folders by default. */
internal data class MissionLibraryDeletion(
    val routeFolder: Boolean = false,
    val poiFolder: Boolean = false,
)

internal data class MissionLibraryRemoval(
    val routeIds: Set<String> = emptySet(),
    val poiFileName: String? = null,
    val folderIds: Set<String> = emptySet(),
)

/** Map changes a sync or a mission delete asks for: shown and hidden GPX ids, and whether files changed. */
internal data class MissionLibraryMapChanges(
    val show: Set<String> = emptySet(),
    val hide: Set<String> = emptySet(),
    val routesChanged: Boolean = false,
    val poiChanged: Boolean = false,
) {
    operator fun plus(other: MissionLibraryMapChanges): MissionLibraryMapChanges =
        MissionLibraryMapChanges(
            show = show + other.show,
            hide = hide + other.hide,
            routesChanged = routesChanged || other.routesChanged,
            poiChanged = poiChanged || other.poiChanged,
        )
}

/**
 * A mission's folders as its delete popup offers them and the Library lists them; a folder the user deleted is
 * not offered.
 */
internal data class MissionLibraryFolders(
    val routeFolderName: String? = null,
    val routeFileCount: Int = 0,
    val poiFolderName: String? = null,
    val routeFolderId: String? = null,
    val poiFolderId: String? = null,
)

/**
 * The files a mission delete removes. Only checked folders the user still has are deleted, and only the linked
 * files still in them: a file the user moved out of a folder stays.
 */
internal fun missionLibraryRemoval(
    link: MissionLibraryLink,
    choice: MissionLibraryDeletion,
    organization: PhoneLibraryOrganization,
): MissionLibraryRemoval {
    val routeFolder = link.routeFolderId?.takeIf { choice.routeFolder && organization.folder(it) != null }
    val poiFolder = link.poiFolderId?.takeIf { choice.poiFolder && organization.folder(it) != null }
    val routeIds =
        if (routeFolder == null) {
            emptySet()
        } else {
            link.days.values
                .map(MissionLibraryDayFile::routeId)
                .filterTo(LinkedHashSet()) { organization.entries[missionRouteKey(it)]?.folderId == routeFolder }
        }
    val poiFile =
        link.poiFileName?.takeIf {
            poiFolder != null && organization.entries[missionPoiKey(it)]?.folderId == poiFolder
        }
    return MissionLibraryRemoval(routeIds, poiFile, setOfNotNull(routeFolder, poiFolder))
}

internal fun MissionLibraryLink.folders(organization: PhoneLibraryOrganization): MissionLibraryFolders {
    val routeFolder = routeFolderId?.let(organization::folder)
    val routeFiles =
        routeFolder?.let { folder ->
            days.values.count { organization.entries[missionRouteKey(it.routeId)]?.folderId == folder.id }
        } ?: 0
    val poiFolder = poiFolderId?.let(organization::folder)
    return MissionLibraryFolders(routeFolder?.name, routeFiles, poiFolder?.name, routeFolder?.id, poiFolder?.id)
}

/** A night's finish as a POI, named after its overnight stop, or "Night N" when the plan names none. */
internal fun missionNightPoint(
    day: MissionPlanDay,
    finish: GeoPoint,
    names: MissionLibraryNames,
): PoiSqlitePoint {
    // A moved night awaiting review may no longer be at its old stay, so it shows as a plain night until then.
    val stay = day.takeUnless(MissionPlanDay::stopReviewRequired)
    val name = stay?.overnight?.trim()?.takeIf(String::isNotEmpty) ?: names.night(day.dayNumber)
    val tourism =
        when (stay?.overnightType) {
            MissionOvernight.REFUGE -> "alpine_hut"
            MissionOvernight.CAMPSITE, MissionOvernight.BIVOUAC -> "camp_site"
            else -> "information"
        }
    return PoiSqlitePoint(
        lat = finish.latitude,
        lon = finish.longitude,
        categoryName = names.nightsCategory,
        tags = linkedMapOf("name" to name, "tourism" to tourism),
    )
}

internal fun List<PoiSqlitePoint>.missionPoiContentKey(): String {
    val parts = map { "${it.lat},${it.lon},${it.tags["name"]},${it.tags["tourism"]}" }
    return parts.joinToString(";")
}

/** Full GPX files the map shows again: no remaining mission still cuts its days from them. */
internal fun missionSourcesToShow(
    released: Collection<String>,
    remaining: Collection<MissionLibraryLink>,
): Set<String> {
    val stillUsed = remaining.flatMapTo(HashSet(), MissionLibraryLink::sourceRouteIds)
    return released.filterTo(LinkedHashSet()) { it !in stillUsed }
}

internal fun missionRouteKey(routeId: String): String = "gpx/$routeId"

internal fun missionPoiKey(fileName: String): String = "poi/$fileName"

/** Files the mission writes sit in its folder as a chosen place, so they never sort into a preset folder. */
internal fun PhoneLibraryOrganization.withMissionEntries(
    keys: List<String>,
    folderId: String,
): PhoneLibraryOrganization =
    copy(
        entries =
            entries +
                keys.map { key ->
                    val entry = entries[key] ?: PhoneLibraryEntryOrganization()
                    key to entry.copy(folderId = folderId, folderChosen = true)
                },
    )
