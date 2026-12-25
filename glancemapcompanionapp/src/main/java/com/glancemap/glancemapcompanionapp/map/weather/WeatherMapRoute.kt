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

/** The one thing to know about a run of moments: the first weather still to come, or that it stays dry. */
internal sealed interface WeatherMapOutlook {
    /** [kind] is the worst of the spell; [more] when another spell follows it. */
    data class Wet(
        val kind: WeatherMapKind,
        val fromEpochSeconds: Long,
        val untilEpochSeconds: Long,
        val more: Boolean,
    ) : WeatherMapOutlook

    /** Dry up to [untilEpochSeconds], the last moment the forecast reaches; [complete] when that is the end. */
    data class Dry(
        val untilEpochSeconds: Long,
        val complete: Boolean,
    ) : WeatherMapOutlook
}

/** Two showers closer than this read as one spell: forecasts do not time them better. */
private const val SAME_SPELL_SECONDS = 20L * 60L

/** Null when no step from [fromEpochSeconds] on has a forecast. Steps already past are left out. */
internal fun weatherMapOutlook(
    steps: List<WeatherMapStep>,
    fromEpochSeconds: Long = Long.MIN_VALUE,
): WeatherMapOutlook? {
    val ahead =
        steps
            .zipWithNext { step, next -> Moment(step.epochSeconds, next.epochSeconds, step.condition) }
            .filter { it.until > fromEpochSeconds }
    val known = ahead.dropWhile { it.condition == null }.takeWhile { it.condition != null }
    if (known.isEmpty()) return null
    val spells = mutableListOf<WeatherMapOutlook.Wet>()
    known.forEach { moment ->
        val kind = moment.condition?.kind ?: return@forEach
        val last = spells.lastOrNull()
        if (last != null && moment.from - last.untilEpochSeconds <= SAME_SPELL_SECONDS) {
            spells[spells.lastIndex] = last.copy(kind = maxOf(last.kind, kind), untilEpochSeconds = moment.until)
        } else {
            spells += WeatherMapOutlook.Wet(kind, moment.from, moment.until, more = false)
        }
    }
    return spells.firstOrNull()?.copy(more = spells.size > 1)
        ?: WeatherMapOutlook.Dry(known.last().until, complete = known.last() == ahead.last())
}

private data class Moment(
    val from: Long,
    val until: Long,
    val condition: WeatherMapCondition?,
)

/** The forecast at one place, step by step until it ends. */
internal fun WeatherMapForecast.stepsAt(point: GeoPoint): List<WeatherMapStep> =
    (0..frameCount).map { frame ->
        val time = startEpochSeconds + frame * stepSeconds
        WeatherMapStep(time, 0.0, conditionAt(point, time))
    }
