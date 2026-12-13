package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.glancemapcompanionapp.map.gpx.defaultPhoneHikeRouting
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.poi.PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterHikeProfileParams
import com.glancemap.trailcore.routing.BRouterMissingRoutingDataException
import com.glancemap.trailcore.routing.BRouterRoutePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * How BRouter should choose paths for a route being built: the choices saved in Settings > GPX creation. The hike
 * tuning is part of them so a changed value routes every section again instead of reusing one calculated before.
 */
internal data class PhoneRouteOptions(
    val preset: BRouterRoutePreset = BRouterRoutePreset.BALANCED_HIKE,
    val useElevation: Boolean = true,
    val allowFerries: Boolean = false,
    val hike: BRouterHikeProfileParams = defaultPhoneHikeRouting,
)

/** One routed section between two placed points. Equal sections are calculated only once per draft. */
internal data class PhoneRouteLeg(
    val origin: GeoPoint,
    val destination: GeoPoint,
    val options: PhoneRouteOptions,
    val online: Boolean,
)

/** What the map and the route card show for the route being built. */
internal data class PhoneRouteDraft(
    val waypoints: List<GeoPoint>,
    /** One entry per section between [waypoints]; null until that section is routed. */
    val legs: List<List<TrailPoint>?>,
    /** Totals of the last complete route; kept while [isUpdating] so the card does not flicker. */
    val summary: PhoneRouteSelectionPreview? = null,
    val isUpdating: Boolean = false,
    val error: String? = null,
    /** The error came from routing files missing on this phone, so going online may route it. */
    val missingRoutingData: Boolean = false,
) {
    val isReady: Boolean
        get() = legs.isNotEmpty() && legs.all { it != null } && summary != null && !isUpdating && error == null
}

/** The points and choices a draft is calculated from. */
internal data class PhoneRouteDraftRequest(
    val waypoints: List<GeoPoint>,
    val options: PhoneRouteOptions,
    val online: Boolean,
    /** An existing route that the new sections continue. */
    val existingPoints: List<TrailPoint> = emptyList(),
) {
    val legs: List<PhoneRouteLeg>
        get() = waypoints.zipWithNext { from, to -> PhoneRouteLeg(from, to, options, online) }
}

/**
 * Routes a draft one section at a time, so adding a point only calculates the new section and
 * undoing one calculates nothing. Must be used from one thread, as [scope]'s dispatcher is.
 */
internal class PhoneRouteDraftRouter(
    private val scope: CoroutineScope,
    private val route: suspend (PhoneRouteLeg) -> List<TrailPoint>,
    private val summarize: suspend (List<TrailPoint>) -> PhoneRouteSelectionPreview?,
    private val errorMessage: (Throwable) -> String,
    private val onChanged: (PhoneRouteDraft?) -> Unit,
) {
    private val routedLegs = mutableMapOf<PhoneRouteLeg, List<TrailPoint>>()
    private var request: PhoneRouteDraftRequest? = null
    private var summary: PhoneRouteSelectionPreview? = null
    private var job: Job? = null
    private var legInProgress: PhoneRouteLeg? = null

    /** Calculates what [next] still needs. A section already in progress continues if [next] still uses it. */
    fun update(next: PhoneRouteDraftRequest) {
        request = next
        if (next.legs.isEmpty()) {
            stop()
            summary = null
            onChanged(PhoneRouteDraft(next.waypoints, emptyList()))
            return
        }
        publish(isUpdating = true)
        val keepsWorking = job?.isActive == true && legInProgress in next.legs
        if (!keepsWorking) {
            stop()
            start()
        }
    }

    fun clear() {
        stop()
        routedLegs.clear()
        request = null
        summary = null
        onChanged(null)
    }

    /** The whole route, or null while any section is missing. */
    fun routePoints(): List<TrailPoint>? {
        val current = request
        val legs = current?.legs.orEmpty().mapNotNull { routedLegs[it] }
        if (current == null || legs.size < current.legs.size) return null
        val sections = listOf(current.existingPoints).filter { it.isNotEmpty() } + legs
        return joinPhoneRouteSections(sections).takeIf { it.size >= 2 }
    }

    private fun stop() {
        job?.cancel()
        job = null
        legInProgress = null
    }

    @Suppress("TooGenericExceptionCaught") // Routing and profile building fail with varied exception types.
    private fun start() {
        job =
            scope.launch {
                try {
                    while (true) {
                        val leg = request?.legs?.firstOrNull { it !in routedLegs } ?: break
                        legInProgress = leg
                        val points = route(leg)
                        ensureActive()
                        routedLegs[leg] = points
                        legInProgress = null
                        publish(isUpdating = true)
                    }
                    val total = routePoints()?.let { summarize(it) }
                    ensureActive()
                    summary = total
                    publish(isUpdating = false)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    ensureActive()
                    legInProgress = null
                    summary = null
                    val missingData = error.isMissingRoutingData()
                    publish(isUpdating = false, error = errorMessage(error), missingData = missingData)
                }
            }
    }

    private fun publish(
        isUpdating: Boolean,
        error: String? = null,
        missingData: Boolean = false,
    ) {
        val current = request ?: return
        onChanged(
            PhoneRouteDraft(
                waypoints = current.waypoints,
                legs = current.legs.map { routedLegs[it] },
                summary = summary,
                isUpdating = isUpdating,
                error = error,
                missingRoutingData = missingData,
            ),
        )
    }
}

internal fun List<GeoPoint>.canReturnToStart(): Boolean {
    val hasRoom = size in 2 until PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS
    return hasRoom && first() != last()
}

internal fun List<GeoPoint>.returningToStart(): List<GeoPoint> = if (canReturnToStart()) this + first() else this

/** Joins sections end to end. A section's last turn hint, "arrive", only belongs at the end of the route. */
internal fun joinPhoneRouteSections(sections: List<List<TrailPoint>>): List<TrailPoint> =
    mergePhoneRouteSections(
        sections.mapIndexed { index, section ->
            if (index == sections.lastIndex || section.isEmpty()) {
                section
            } else {
                section.dropLast(1) + section.last().copy(guidanceHint = null)
            }
        },
    )

/** Offline routing found no routing file for part of the route; the planner wraps that error. */
internal fun Throwable.isMissingRoutingData(): Boolean {
    val causes = generateSequence(this) { it.cause }
    return causes.any { it is BRouterMissingRoutingDataException }
}
