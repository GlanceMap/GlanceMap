package com.glancemap.glancemapwearos.presentation.features.routetools

import android.content.res.Resources
import com.glancemap.glancemapwearos.R
import kotlin.math.roundToInt

private const val KILOMETERS_PER_MILE = 1.609344
private const val MIN_LOOP_DISTANCE_KM = 2
private const val MAX_LOOP_DISTANCE_KM = 60

/**
 * The loop distance as it is shown and stepped: whole kilometres, or whole miles. It is kept in whole kilometres,
 * which are fine enough for every whole mile to come back as itself.
 */
internal fun RouteToolOptions.loopDistanceInUnit(): Int =
    if (isMetric) {
        loopDistanceKm
    } else {
        (loopDistanceKm / KILOMETERS_PER_MILE).roundToInt()
    }

internal fun RouteToolOptions.withLoopDistanceInUnit(distance: Int): RouteToolOptions {
    val kilometers = if (isMetric) distance else (distance * KILOMETERS_PER_MILE).roundToInt()
    return copy(loopDistanceKm = kilometers.coerceIn(MIN_LOOP_DISTANCE_KM, MAX_LOOP_DISTANCE_KM))
}

/** The distance to plan: the kilometres or miles shown, not the kilometres they are kept as. */
internal fun RouteToolOptions.loopDistanceToPlanKm(): Double =
    if (isMetric) {
        loopDistanceKm.toDouble()
    } else {
        loopDistanceInUnit() * KILOMETERS_PER_MILE
    }

/** The whole kilometres or miles nearest to a suggested distance. */
internal fun RouteToolOptions.withLoopDistanceNearest(distanceMeters: Int): RouteToolOptions {
    val kilometers = distanceMeters / 1_000.0
    return withLoopDistanceInUnit((if (isMetric) kilometers else kilometers / KILOMETERS_PER_MILE).roundToInt())
}

internal fun RouteToolOptions.loopDistanceLabel(resources: Resources): String {
    val label = if (isMetric) R.string.gpx_km else R.string.settings_mi
    return resources.getString(label, loopDistanceInUnit())
}
