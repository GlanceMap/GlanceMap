package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** One sign on the map: where a trail starts, or several trails that start too close together to draw apart. */
internal data class TrailStart(
    val point: GeoPoint,
    val trails: List<NearbyTrail>,
)

/** What the map shows of the list. */
internal data class TrailsMapState(
    /** The listed trails, with their ends as far as these are known by now. */
    val trails: List<NearbyTrail> = emptyList(),
    val starts: List<TrailStart> = emptyList(),
    /** The trails the hiker tapped where several share the ground; only these stay in colour. Empty for all. */
    val picked: List<NearbyTrail> = emptyList(),
)

/** Follows the filtered list for the map, and keeps the trails picked by a tap where several of them meet. */
internal class TrailsOnMap(
    scope: CoroutineScope,
    shown: StateFlow<FilteredTrails>,
    summaries: StateFlow<Map<String, TrailSummary>>,
) {
    private val metersPerDp = MutableStateFlow(0.0)
    private val pickedIds = MutableStateFlow(emptySet<String>())

    val state: StateFlow<TrailsMapState> =
        combine(shown, summaries, metersPerDp, pickedIds) { list, known, scale, ids ->
            val trails = list.listed.map { it.copy(ends = it.endsWith(known[it.trail.id])) }
            val picked = trails.filter { it.trail.id in ids }
            // Trails that left the list, by a move or a filter, are not picked again when they come back.
            if (picked.isEmpty()) pickedIds.compareAndSet(ids, emptySet())
            TrailsMapState(trails, picked.ifEmpty { trails }.starts(SIGN_SPACE_DP * scale), picked)
        }.stateIn(scope, SharingStarted.Eagerly, TrailsMapState())

    /** The map came to rest at this scale. Steps keep the signs still while only the latitude changes it a little. */
    fun showScale(next: Double) {
        metersPerDp.value = if (next > 0) 2.0.pow((log2(next) * SCALE_STEPS).roundToInt() / SCALE_STEPS) else 0.0
    }

    fun pick(trails: List<NearbyTrail>) {
        pickedIds.value = trails.map { it.trail.id }.toSet()
    }

    /** Back to the whole list; false when it is already shown. */
    fun leavePick(): Boolean {
        val left = state.value.picked.isNotEmpty()
        pickedIds.value = emptySet()
        return left
    }

    private companion object {
        /** About the width of a sign, so two signs never hide each other. */
        const val SIGN_SPACE_DP = 22.0
        const val SCALE_STEPS = 4.0
    }
}

/**
 * The known starts, those within [spaceMeters] of each other as one, at a start that really exists. The order does not
 * depend on the map's position, so signs do not change places while the list is sorted again.
 */
internal fun List<NearbyTrail>.starts(spaceMeters: Double): List<TrailStart> {
    var left = mapNotNull { trail -> trail.ends?.let { it.start to trail } }.sortedBy { (_, trail) -> trail.trail.id }
    return buildList {
        while (left.isNotEmpty()) {
            val point = left.first().first
            val (near, others) = left.partition { (start, _) -> haversineDistanceMeters(point, start) <= spaceMeters }
            add(TrailStart(point, near.map { (_, trail) -> trail }))
            left = others
        }
    }
}

/**
 * The trails a finger at [point] can mean, nearest first: those of the sign it touches, else the closest line within
 * [reachMeters] and every line too close to that one to be told apart. Picked trails go before the faded ones.
 */
internal fun TrailsMapState.trailsAt(
    point: GeoPoint,
    reachMeters: Double,
): List<NearbyTrail> {
    val sign =
        starts
            .map { it to haversineDistanceMeters(it.point, point) }
            .filter { (_, meters) -> meters <= reachMeters * SIGN_REACH }
            .minByOrNull { (_, meters) -> meters }
            ?.first
    return sign?.trails ?: picked.linesAt(point, reachMeters).ifEmpty { trails.linesAt(point, reachMeters) }
}

private fun List<NearbyTrail>.linesAt(
    point: GeoPoint,
    reachMeters: Double,
): List<NearbyTrail> {
    val near =
        mapNotNull { nearby -> nearby.lines.metersFrom(point)?.let { nearby to it } }
            .filter { (_, meters) -> meters <= reachMeters }
            .sortedBy { (_, meters) -> meters }
    val closest = near.firstOrNull()?.second ?: return emptyList()
    val together = closest + reachMeters * TOGETHER_REACH
    return near.takeWhile { (_, meters) -> meters <= together }.map { (trail, _) -> trail }
}

/** Shares of a finger's reach: half a sign, and lines that touch or run side by side. */
private const val SIGN_REACH = 0.6
private const val TOGETHER_REACH = 0.3
