package com.glancemap.glancemapcompanionapp.map.poi

import kotlin.math.abs
import kotlin.math.cos

/**
 * POIs at the same place, which would hide each other on the map. Both renderers draw one marker per stack, at
 * the first POI's real position, and the place card steps through the stack. A lone POI is a stack of one.
 */
internal data class PhoneMapPoiStack(
    val pois: List<PhoneMapPoi>,
) {
    init {
        require(pois.isNotEmpty())
    }

    /** The POI the stack's marker shows and a tap on it opens. */
    val top: PhoneMapPoi get() = pois.first()

    /** The count drawn on the marker, or null for a lone POI. */
    val badgeText: String? get() = phoneMapPoiStackBadgeText(pois.size)
}

/**
 * Groups POIs within [radiusMeters] of each other into stacks. The order is stable however the viewport query
 * returns them (source file, then id, inside and across stacks), so a refresh never reorders the card's arrows.
 * Each stack gathers the POIs near its first one; at most a few hundred POIs are on screen, so one plain pass is
 * enough.
 */
internal fun List<PhoneMapPoi>.phoneMapPoiStacks(
    radiusMeters: Double = PHONE_MAP_POI_STACK_RADIUS_METERS,
): List<PhoneMapPoiStack> {
    val sorted = sortedWith(PHONE_MAP_POI_STACK_ORDER)
    val taken = BooleanArray(sorted.size)
    val stacks = ArrayList<PhoneMapPoiStack>(sorted.size)
    for (index in sorted.indices) {
        if (taken[index]) continue
        val seed = sorted[index]
        taken[index] = true
        val members = mutableListOf(seed)
        for (other in index + 1 until sorted.size) {
            if (!taken[other] && seed.isWithin(sorted[other], radiusMeters)) {
                taken[other] = true
                members += sorted[other]
            }
        }
        stacks += PhoneMapPoiStack(members)
    }
    return stacks
}

/** The stack [poi] is drawn in among these POIs, or a stack of its own when it is no longer among them. */
internal fun List<PhoneMapPoiStack>.stackOf(poi: PhoneMapPoi): PhoneMapPoiStack {
    val drawnIn = firstOrNull { stack -> stack.pois.any { it.id == poi.id } }
    return drawnIn ?: PhoneMapPoiStack(listOf(poi))
}

/** The POI [step] places after [poi] in this stack, wrapping round at either end; [poi] when it is not here. */
internal fun PhoneMapPoiStack.stepFrom(
    poi: PhoneMapPoi,
    step: Int,
): PhoneMapPoi {
    val index = pois.indexOfFirst { it.id == poi.id }
    return if (index < 0) poi else pois[Math.floorMod(index + step, pois.size)]
}

/** "2" to "9", then "9+"; null for a single POI, which gets no count. */
internal fun phoneMapPoiStackBadgeText(count: Int): String? =
    when {
        count <= 1 -> null
        count > MAX_SHOWN_STACK_COUNT -> "$MAX_SHOWN_STACK_COUNT+"
        else -> count.toString()
    }

private fun PhoneMapPoi.isWithin(
    other: PhoneMapPoi,
    radiusMeters: Double,
): Boolean {
    val northMeters = (other.location.latitude - location.latitude) * METERS_PER_DEGREE
    if (abs(northMeters) > radiusMeters) return false
    val eastMeters =
        (other.location.longitude - location.longitude) * METERS_PER_DEGREE *
            cos(Math.toRadians(location.latitude))
    return northMeters * northMeters + eastMeters * eastMeters <= radiusMeters * radiusMeters
}

private val PHONE_MAP_POI_STACK_ORDER = compareBy<PhoneMapPoi>({ it.sourceId }, { it.id })

/** POIs this close are one place: two files with the same hut, or a hut and its spring. */
internal const val PHONE_MAP_POI_STACK_RADIUS_METERS = 2.0
private const val MAX_SHOWN_STACK_COUNT = 9
private const val METERS_PER_DEGREE = 111_320.0
