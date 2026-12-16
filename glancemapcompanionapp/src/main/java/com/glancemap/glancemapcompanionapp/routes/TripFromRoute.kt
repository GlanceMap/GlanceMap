package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.tripSource
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import java.time.LocalDate
import java.util.UUID

internal const val MISSING_GPX = "This GPX is no longer in your library. Import it again or choose another route."

/** A one-hiker trip of [days] consecutive hiking days from [startDate], for one GPX split into its stages. */
internal fun tripUpdateForRoute(
    name: String,
    startDate: LocalDate,
    days: Int,
    startTime: String?,
    stageSplit: TripStageSplit = TripStageSplit.WALKING_TIME,
): TripUpdate =
    TripUpdate(
        name = name,
        startDate = startDate.toString(),
        endDate = startDate.plusDays(days - 1L).toString(),
        people = 1,
        notes = null,
        defaultStartTime = startTime,
        defaultBreakMinutes = TRIP_DEFAULT_BREAK_MINUTES,
        stageSplit = stageSplit,
    )

/** The GPX a new trip is built from: a saved Library route, or a GPX file that is saved to the Library first. */
internal sealed interface TripRouteSource {
    data class Library(
        val routeId: String,
    ) : TripRouteSource

    /** A map-folder GPX or one received from the watch; [sourceExportId] ties a received copy to its saved route. */
    data class File(
        val uri: Uri,
        val sourceExportId: String? = null,
    ) : TripRouteSource
}

/** What the New trip popup needs to load a GPX: the Library's GPX and a way to save a file into it. */
internal class TripGpxPick(
    val choices: List<PhoneLibraryItem>,
    val onImport: (TripRouteSource, (RouteLibraryRoute?) -> Unit) -> Unit,
)

/**
 * The GPX the trip screen works with: the saved [routes] its days point at, and the [choices] its Load GPX
 * pickers offer, which are every GPX the Library lists, in root, user, preset and trip folders alike.
 */
internal data class TripGpxLibrary(
    val routes: List<RouteLibraryRoute> = emptyList(),
    val choices: List<PhoneLibraryItem> = routes.map(PhoneLibraryItem::Gpx),
)

/**
 * The Library GPX a trip day can use: saved routes, and map-folder GPX (phone recordings among them) or files
 * received from the watch, which are saved to the Library when picked. Items listed only for the map are left out.
 */
internal fun tripGpxChoices(libraryGpx: List<PhoneLibraryItem>): List<PhoneLibraryItem> {
    val usable = { item: PhoneLibraryItem -> item is PhoneLibraryItem.Gpx || phoneHikeGpxFile(item.key) != null }
    return libraryGpx.filter(usable)
}

/** The route source for a GPX picked from [tripGpxChoices]; null for anything a trip cannot use. */
internal fun PhoneLibraryItem.tripRouteSource(): TripRouteSource? =
    when (this) {
        is PhoneLibraryItem.Gpx -> TripRouteSource.Library(route.id)
        else -> phoneHikeGpxFile(key)?.tripSource()
    }

/**
 * The Library route for [source], saving a GPX file into the Library first. The saved file is not selected: a GPX
 * picked for a trip stays off the map and does not become the Activity's Today's hike; the trip shows it.
 */
internal suspend fun RouteLibraryRepository.routeIdFor(source: TripRouteSource): String =
    when (source) {
        is TripRouteSource.Library -> source.routeId
        is TripRouteSource.File ->
            importOpenedRoute(source.uri, select = false, sourceExportId = source.sourceExportId).id
    }

/**
 * The route a plan cuts its days from. A day GPX a trip wrote is that trip's output: the trip rewrites it
 * on every edit and deletes it with the day. So a plan that picks one of [tripDayFiles] gets its own copy, and
 * later edits or deletes in the first trip leave the second one's route alone.
 */
internal suspend fun RouteLibraryRepository.tripInputRouteId(
    routeId: String,
    tripDayFiles: Set<String>,
    copyName: (RouteLibraryRoute) -> String,
): String {
    if (routeId !in tripDayFiles) return routeId
    val route = load().routes.firstOrNull { it.id == routeId }
    val bytes = routeMapBytes(routeId)
    require(route != null && bytes != null) { MISSING_GPX }
    val copyId = UUID.randomUUID().toString()
    saveGpxRoute(copyName(route), bytes, replace = RouteLibraryReplacement(copyId))
    return copyId
}

/** A new trip's GPX, saved in the Library, with the hiking days it covers and its profile. */
internal class TripPlannedRoute(
    val routeId: String,
    val days: Int,
    val details: RouteLibraryRouteDetails,
)

/**
 * The selected new trip's GPX: one is split across all its hiking days; several follow each other, each over
 * its next [TripPlannedRoute.days] hiking days and split there by the saved preference.
 */
internal suspend fun TripPlanRepository.planNewTripRoutes(
    routes: List<TripPlannedRoute>,
): TripPlanRepository.TripPlanIndex {
    routes.singleOrNull()?.let { return planSelectedTripRoute(it.routeId, it.details) }
    val current = load()
    val trip = requireNotNull(current.selectedTrip) { "Choose a trip before loading its GPX." }
    val hikes =
        current.days
            .filter { it.tripId == trip.id && !it.isRestDay }
            .sortedBy { it.dayNumber }
    require(routes.isNotEmpty() && routes.sumOf { it.days } == hikes.size) { "Give each hiking day one GPX." }
    var index = current
    var first = 0
    routes.forEach { route ->
        val dayIds = hikes.subList(first, first + route.days).map { it.id }
        val profile = route.details.profile
        index =
            if (dayIds.size == 1) {
                assignRoute(dayIds.single(), route.routeId)
            } else {
                planStages(
                    trip.id,
                    route.routeId,
                    dayIds,
                    profile.suggestStageStops(dayIds.size, trip.stageSplit),
                    profile.totalDistanceMeters,
                )
            }
        first += route.days
    }
    return index
}

/**
 * Fails when [routes] cannot fill a new trip of [update], before anything is saved: several GPX must cover its
 * hiking days exactly, and each GPX needs a GPX point for every stop between the days it covers. These are the
 * checks [planNewTripRoutes] makes after the trip is saved, so a failure there no longer leaves a trip behind.
 */
internal fun checkNewTripRoutes(
    routes: List<TripPlannedRoute>,
    update: TripUpdate,
) {
    if (routes.isEmpty()) return
    val hikes = emptyList<TripPlanDay>().scheduleTrip(tripId = "", update).count { !it.isRestDay }
    val split = routes.singleOrNull()?.let { listOf(it to hikes) } ?: routes.map { it to it.days }
    require(hikes > 0 && split.sumOf { it.second } == hikes) { "Give each hiking day one GPX." }
    split
        .filter { (_, days) -> days > 1 }
        .forEach { (route, days) -> route.details.profile.suggestStageStops(days, update.stageSplit) }
}

/** One GPX for the whole selected trip, split across its hiking days by the saved preference. */
internal suspend fun TripPlanRepository.planSelectedTripRoute(
    routeId: String,
    details: RouteLibraryRouteDetails,
): TripPlanRepository.TripPlanIndex {
    val current = load()
    val trip =
        requireNotNull(current.selectedTrip) { "Choose a trip before loading its GPX." }
    val tripId = trip.id
    val hikes =
        current.days
            .filter { it.tripId == tripId && !it.isRestDay }
            .sortedBy { it.dayNumber }
    require(hikes.isNotEmpty()) { "Add a hiking day before loading a GPX." }
    return if (hikes.size == 1) {
        assignRoute(hikes.single().id, routeId)
    } else {
        planStages(
            tripId,
            routeId,
            hikes.map { it.id },
            details.profile.suggestStageStops(hikes.size, trip.stageSplit),
            details.profile.totalDistanceMeters,
        )
    }
}
