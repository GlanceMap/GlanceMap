package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint

private const val MAX_INTERPOLATION_GAP_MILLIS = 300_000L

/** Recorded wall-clock timeline; unavailable intervals never acquire an invented position. */
internal class ActivityPlayback private constructor(
    private val samples: List<Sample>,
) {
    private data class Sample(
        val index: Int,
        val point: TrailPoint,
        val time: Long,
    )

    val startMillis: Long get() = samples.first().time
    val endMillis: Long get() = samples.last().time
    val durationMillis: Long get() = endMillis - startMillis

    fun positionAt(time: Long): GeoPoint? {
        val index = samples.binarySearchBy(time) { it.time }
        if (index >= 0) return samples[index].point.location
        val nextIndex = -index - 1
        return if (nextIndex == 0 || nextIndex == samples.size) null else interpolate(nextIndex, time)
    }

    private fun interpolate(
        nextIndex: Int,
        time: Long,
    ): GeoPoint? {
        val before = samples[nextIndex - 1]
        val after = samples[nextIndex]
        val interval = after.time - before.time
        val boundary = after.point.startsNewSegment || after.point.hasPlaybackDiscontinuity
        if (after.index != before.index + 1 ||
            boundary ||
            interval > MAX_INTERPOLATION_GAP_MILLIS
        ) {
            return null
        }
        val fraction = (time - before.time).toDouble() / interval
        val a = before.point.location
        val b = after.point.location
        val longitudeDelta = (b.longitude - a.longitude + 540.0) % 360.0 - 180.0
        return GeoPoint(
            a.latitude + (b.latitude - a.latitude) * fraction,
            (a.longitude + longitudeDelta * fraction + 540.0) % 360.0 - 180.0,
        )
    }

    companion object {
        fun create(points: List<TrailPoint>): ActivityPlayback? {
            val samples =
                points.mapIndexedNotNull { index, point ->
                    point.timestampMillis?.let { Sample(index, point, it) }
                }
            if (samples.size < 2 ||
                samples.zipWithNext().any { (a, b) -> b.time <= a.time } ||
                samples.last().time - samples.first().time <= 0L
            ) {
                return null
            }
            return ActivityPlayback(samples)
        }
    }
}
