package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import java.time.Instant

/** How many places the planned timeline is sampled at; a 30-second flyover at 60 frames a second shows 1,800. */
private const val PLANNED_SAMPLE_COUNT = 2_000

/** Where playback is, and how far along the played track that is. */
internal data class ActivityPlaybackPosition(
    val location: GeoPoint,
    val distanceMeters: Double,
)

/** What playback plays: the recorded times of a GPX, or an estimate for one without usable times. */
internal interface ActivityPlaybackTimeline {
    val durationMillis: Long

    /** The clock time at the start. Null for an estimate without a departure, which has no clock time to show. */
    val start: Instant?

    /** True when the times are planned from pace, terrain and stops instead of recorded. */
    val isEstimated: Boolean

    val totalDistanceMeters: Double

    /** Null where the recording has no position. */
    fun positionAt(elapsedMillis: Long): ActivityPlaybackPosition?

    /** The track at a distance in the direction played, for looking ahead. */
    fun locationAt(distanceMeters: Double): GeoPoint?
}

/**
 * Recorded times when most of the track has usable ones, else the planned timeline. A few timed points, such as a
 * start and an end, would leave the marker missing for most of the route.
 */
internal fun activityPlaybackTimeline(
    model: PhoneHikeRouteModel,
    planned: PhoneHikeTimeline,
    departure: Instant?,
): ActivityPlaybackTimeline {
    val recorded = ActivityPlayback.create(model.route.points)?.takeIf { it.covers(model.route.points.size) }
    return if (recorded != null) {
        RecordedPlaybackTimeline(recorded, model)
    } else {
        PlannedPlaybackTimeline(model, planned, departure)
    }
}

/** A recording runs in the order of its GPX, also when the plan walks the route the other way. */
private class RecordedPlaybackTimeline(
    private val playback: ActivityPlayback,
    private val model: PhoneHikeRouteModel,
) : ActivityPlaybackTimeline {
    override val durationMillis: Long get() = playback.durationMillis
    override val start: Instant = Instant.ofEpochMilli(playback.startMillis)
    override val isEstimated: Boolean get() = false
    override val totalDistanceMeters: Double get() = model.totalDistanceMeters

    override fun positionAt(elapsedMillis: Long): ActivityPlaybackPosition? =
        playback.placeAt(playback.startMillis + elapsedMillis)?.let { place ->
            val from = distanceOf(place.fromIndex)
            ActivityPlaybackPosition(place.location, from + (distanceOf(place.toIndex) - from) * place.fraction)
        }

    override fun locationAt(distanceMeters: Double): GeoPoint? {
        val modelDistance = if (model.reversed) totalDistanceMeters - distanceMeters else distanceMeters
        return model.atDistance(modelDistance)?.coordinate
    }

    private fun distanceOf(index: Int): Double =
        if (model.reversed) {
            totalDistanceMeters - model.distances[model.distances.lastIndex - index]
        } else {
            model.distances[index]
        }
}

/**
 * The plan's own timeline, with its activity profile, pace, terrain and stops. [PhoneHikeTimeline.atSeconds]
 * searches for each time, so the timeline is sampled once and frames only look up the distance between samples.
 */
private class PlannedPlaybackTimeline(
    private val model: PhoneHikeRouteModel,
    planned: PhoneHikeTimeline,
    override val start: Instant?,
) : ActivityPlaybackTimeline {
    private val seconds: DoubleArray
    private val distances: DoubleArray

    init {
        val total = model.totalDistanceMeters
        val stops = planned.stops.groupBy { it.position.distanceMeters }
        val places = (0..PLANNED_SAMPLE_COUNT).map { total * it / PLANNED_SAMPLE_COUNT } + stops.keys
        val samples =
            places.distinct().sorted().flatMap { distance ->
                // A stop holds its place from its start to its end.
                stops[distance]?.flatMap { listOf(it.start to distance, it.end to distance) }
                    ?: listOfNotNull(model.atDistance(distance)?.let { planned.secondsAt(it) to distance })
            }
        seconds = DoubleArray(samples.size) { samples[it].first }
        distances = DoubleArray(samples.size) { samples[it].second }
        // Rounding next to a stop must not make time run backwards.
        for (index in 1 until seconds.size) seconds[index] = maxOf(seconds[index], seconds[index - 1])
    }

    override val durationMillis: Long = (planned.totalSeconds * 1_000.0).toLong()
    override val isEstimated: Boolean get() = true
    override val totalDistanceMeters: Double get() = model.totalDistanceMeters

    override fun positionAt(elapsedMillis: Long): ActivityPlaybackPosition? {
        val distance = distanceAt(elapsedMillis / 1_000.0)
        return locationAt(distance)?.let { ActivityPlaybackPosition(it, distance) }
    }

    override fun locationAt(distanceMeters: Double): GeoPoint? = model.atDistance(distanceMeters)?.coordinate

    private fun distanceAt(elapsedSeconds: Double): Double {
        val found = seconds.binarySearch(elapsedSeconds)
        val next = if (found >= 0) found else -found - 1
        return when {
            found >= 0 || next == 0 -> distances[next]
            next == seconds.size -> distances.last()
            else -> {
                val fraction = (elapsedSeconds - seconds[next - 1]) / (seconds[next] - seconds[next - 1])
                distances[next - 1] + (distances[next] - distances[next - 1]) * fraction
            }
        }
    }
}
