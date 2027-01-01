package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint

/** Where the hiker plans to be at one moment, and the weather there and then; null when no forecast reaches it. */
internal data class WeatherMapStep(
    val epochSeconds: Long,
    val meters: Double,
    val condition: WeatherMapCondition?,
)

/** Part of the route passed in one kind of weather. */
internal data class WeatherMapStretch(
    val kind: WeatherMapKind,
    val startMeters: Double,
    val endMeters: Double,
)

/** The route's wet parts, in order. Each step stands for the way up to the next one. */
internal fun weatherMapStretches(steps: List<WeatherMapStep>): List<WeatherMapStretch> {
    val stretches = mutableListOf<WeatherMapStretch>()
    steps.zipWithNext().forEach { (step, next) ->
        val kind = step.condition?.kind ?: return@forEach
        // A break taken in the rain covers no ground.
        if (next.meters <= step.meters) return@forEach
        val last = stretches.lastOrNull()
        if (last != null && last.kind == kind && last.endMeters >= step.meters) {
            stretches[stretches.lastIndex] = last.copy(endMeters = next.meters)
        } else {
            stretches += WeatherMapStretch(kind, step.meters, next.meters)
        }
    }
    return stretches
}

/**
 * The route between two distances along it, as one line per part of the track: a gap in the GPX is not joined.
 * [distances] holds each point's distance along the route.
 */
internal fun weatherMapLines(
    points: List<TrailPoint>,
    distances: List<Double>,
    stretch: WeatherMapStretch,
): List<List<GeoPoint>> {
    val lines = mutableListOf<MutableList<GeoPoint>>()
    for (index in 1..points.lastIndex) {
        val from = distances[index - 1]
        val to = distances[index]
        val onStretch = to > stretch.startMeters && from < stretch.endMeters
        if (points[index].startsNewSegment || !onStretch || to <= from) continue
        val a = points[index - 1].location
        val b = points[index].location
        val start = a.towards(b, (stretch.startMeters - from) / (to - from))
        val end = a.towards(b, (stretch.endMeters - from) / (to - from))
        val line = lines.lastOrNull()?.takeIf { it.last() == start } ?: mutableListOf(start).also { lines += it }
        line += end
    }
    return lines
}

private fun GeoPoint.towards(
    other: GeoPoint,
    fraction: Double,
): GeoPoint =
    when {
        fraction <= 0.0 -> this
        fraction >= 1.0 -> other
        else ->
            GeoPoint(
                latitude + (other.latitude - latitude) * fraction,
                longitude + (other.longitude - longitude) * fraction,
            )
    }
