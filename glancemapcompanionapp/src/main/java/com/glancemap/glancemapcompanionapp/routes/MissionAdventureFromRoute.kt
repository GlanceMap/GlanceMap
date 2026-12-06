package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri
import com.glancemap.glancemapcompanionapp.hike.missionSource
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import java.time.LocalDate
import java.util.UUID

internal const val MISSING_GPX = "This GPX is no longer in your library. Import it again or choose another route."

/** A one-hiker adventure of [days] consecutive hiking days from [startDate], for one GPX split into its stages. */
internal fun missionAdventureUpdateForRoute(
    name: String,
    startDate: LocalDate,
    days: Int,
    startTime: String?,
    stageSplit: MissionStageSplit = MissionStageSplit.WALKING_TIME,
): MissionAdventureUpdate =
    MissionAdventureUpdate(
        name = name,
        startDate = startDate.toString(),
        endDate = startDate.plusDays(days - 1L).toString(),
        people = 1,
        notes = null,
        defaultStartTime = startTime,
        stageSplit = stageSplit,
    )

/** The GPX a new adventure is built from: a saved Library route, or a GPX file that is saved to the Library first. */
internal sealed interface MissionRouteSource {
    data class Library(
        val routeId: String,
    ) : MissionRouteSource

    /** A map-folder GPX or one received from the watch; [sourceExportId] ties a received copy to its saved route. */
    data class File(
        val uri: Uri,
        val sourceExportId: String? = null,
    ) : MissionRouteSource
}

/** What the New adventure popup needs to load a GPX: the Library's GPX and a way to save a file into it. */
internal class MissionAdventureGpxPick(
    val choices: List<PhoneLibraryItem>,
    val onImport: (MissionRouteSource, (RouteLibraryRoute?) -> Unit) -> Unit,
)

/**
 * The GPX the mission screen works with: the saved [routes] its days point at, and the [choices] its Load GPX
 * pickers offer, which are every GPX the Library lists, in root, user, preset and mission folders alike.
 */
internal data class MissionGpxLibrary(
    val routes: List<RouteLibraryRoute> = emptyList(),
    val choices: List<PhoneLibraryItem> = routes.map(PhoneLibraryItem::Gpx),
)

/**
 * The Library GPX a mission day can use: saved routes, and map-folder GPX (phone recordings among them) or files
 * received from the watch, which are saved to the Library when picked. Items listed only for the map are left out.
 */
internal fun missionGpxChoices(libraryGpx: List<PhoneLibraryItem>): List<PhoneLibraryItem> {
    val usable = { item: PhoneLibraryItem -> item is PhoneLibraryItem.Gpx || phoneHikeGpxFile(item.key) != null }
    return libraryGpx.filter(usable)
}

/** The route source for a GPX picked from [missionGpxChoices]; null for anything a mission cannot use. */
internal fun PhoneLibraryItem.missionRouteSource(): MissionRouteSource? =
    when (this) {
        is PhoneLibraryItem.Gpx -> MissionRouteSource.Library(route.id)
        else -> phoneHikeGpxFile(key)?.missionSource()
    }

/** The Library route for [source], saving a GPX file into the Library first, as Save does in the Library. */
internal suspend fun RouteLibraryRepository.routeIdFor(source: MissionRouteSource): String =
    when (source) {
        is MissionRouteSource.Library -> source.routeId
        is MissionRouteSource.File ->
            requireNotNull(importRoute(source.uri, sourceExportId = source.sourceExportId).selectedRouteId)
    }

/**
 * The route a plan cuts its days from. A day GPX a mission wrote is that mission's output: the mission rewrites it
 * on every edit and deletes it with the day. So a plan that picks one of [missionDayFiles] gets its own copy, and
 * later edits or deletes in the first mission leave the second one's route alone.
 */
internal suspend fun RouteLibraryRepository.missionInputRouteId(
    routeId: String,
    missionDayFiles: Set<String>,
    copyName: (RouteLibraryRoute) -> String,
): String {
    if (routeId !in missionDayFiles) return routeId
    val route = load().routes.firstOrNull { it.id == routeId }
    val bytes = routeMapBytes(routeId)
    require(route != null && bytes != null) { MISSING_GPX }
    val copyId = UUID.randomUUID().toString()
    saveGpxRoute(copyName(route), bytes, replace = RouteLibraryReplacement(copyId))
    return copyId
}

/** One GPX for the whole selected adventure, split across its hiking days by the saved preference. */
internal suspend fun MissionPlanRepository.planSelectedAdventureRoute(
    routeId: String,
    details: RouteLibraryRouteDetails,
): MissionPlanRepository.MissionPlanIndex {
    val current = load()
    val adventure =
        requireNotNull(current.selectedAdventure) { "Choose an adventure before loading its GPX." }
    val adventureId = adventure.id
    val hikes =
        current.days
            .filter { it.adventureId == adventureId && !it.isRestDay }
            .sortedBy { it.dayNumber }
    require(hikes.isNotEmpty()) { "Add a hiking day before loading a GPX." }
    return if (hikes.size == 1) {
        assignRoute(hikes.single().id, routeId)
    } else {
        planStages(
            adventureId,
            routeId,
            hikes.map { it.id },
            details.profile.suggestStageStops(hikes.size, adventure.stageSplit),
            details.profile.totalDistanceMeters,
        )
    }
}
