package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri
import java.time.LocalDate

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

/** What the New adventure popup needs to load a GPX: the Library's routes and a way to save a file into it. */
internal class MissionAdventureGpxPick(
    val routes: List<RouteLibraryRoute>,
    val onImport: (Uri, (RouteLibraryRoute?) -> Unit) -> Unit,
)

/** The Library route for [source], saving a GPX file into the Library first, as Save does in the Library. */
internal suspend fun RouteLibraryRepository.routeIdFor(source: MissionRouteSource): String =
    when (source) {
        is MissionRouteSource.Library -> source.routeId
        is MissionRouteSource.File ->
            requireNotNull(importRoute(source.uri, sourceExportId = source.sourceExportId).selectedRouteId)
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
