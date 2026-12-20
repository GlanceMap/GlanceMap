package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint

private const val MAX_INTERPOLATION_GAP_MILLIS = 300_000L

/** A recorded place: [fraction] of the way from GPX point [fromIndex] to point [toIndex]. */
internal data class ActivityPlaybackPlace(
    val location: GeoPoint,
    val fromIndex: Int,
    val toIndex: Int,
    val fraction: Double,
)

/** Recorded wall-clock timeline; unavailable intervals never acquire an invented position. */
internal class ActivityPlayback private constructor(
    private val samples: List<Sample>,
) {
    private data class Sample(
        /** The point's place in the GPX, which tells how far along the track it is. */
        val index: Int,
        val location: GeoPoint,
        val time: Long,
        /** The recording is not continuous from the previous sample to this one. */
        val afterGap: Boolean,
    )

    val startMillis: Long get() = samples.first().time
    val endMillis: Long get() = samples.last().time
    val durationMillis: Long get() = endMillis - startMillis

    /** Whether enough of a track's [pointCount] points have a place in this timeline to play it by its times. */
    fun covers(pointCount: Int): Boolean = samples.size * 2 >= pointCount

    fun positionAt(time: Long): GeoPoint? = placeAt(time)?.location

    /** How far along the GPX's points the recording is at [time], as a fractional index, also across a gap. */
    fun pointAt(time: Long): Double {
        val found = samples.binarySearchBy(time) { it.time }
        if (found >= 0) return samples[found].index.toDouble()
        val next = (-found - 1).coerceIn(1, samples.lastIndex)
        val before = samples[next - 1]
        val after = samples[next]
        val fraction = ((time - before.time).toDouble() / (after.time - before.time)).coerceIn(0.0, 1.0)
        return before.index + (after.index - before.index) * fraction
    }

    /** When the recording passed the fractional GPX point [point]: the inverse of [pointAt]. */
    fun timeAt(point: Double): Long {
        val found = samples.binarySearchBy(point) { it.index.toDouble() }
        if (found >= 0) return samples[found].time
        val next = (-found - 1).coerceIn(1, samples.lastIndex)
        val before = samples[next - 1]
        val after = samples[next]
        val fraction = ((point - before.index) / (after.index - before.index)).coerceIn(0.0, 1.0)
        return before.time + ((after.time - before.time) * fraction).toLong()
    }

    /** Null where nothing was recorded. */
    fun placeAt(time: Long): ActivityPlaybackPlace? {
        val index = samples.binarySearchBy(time) { it.time }
        if (index >= 0) return samples[index].let { ActivityPlaybackPlace(it.location, it.index, it.index, 0.0) }
        val nextIndex = -index - 1
        return if (nextIndex == 0 || nextIndex == samples.size) null else interpolate(nextIndex, time)
    }

    private fun interpolate(
        nextIndex: Int,
        time: Long,
    ): ActivityPlaybackPlace? {
        val before = samples[nextIndex - 1]
        val after = samples[nextIndex]
        val interval = after.time - before.time
        if (after.afterGap || interval > MAX_INTERPOLATION_GAP_MILLIS) return null
        val fraction = (time - before.time).toDouble() / interval
        val a = before.location
        val b = after.location
        val longitudeDelta = (b.longitude - a.longitude + 540.0) % 360.0 - 180.0
        val location =
            GeoPoint(
                a.latitude + (b.latitude - a.latitude) * fraction,
                (a.longitude + longitudeDelta * fraction + 540.0) % 360.0 - 180.0,
            )
        return ActivityPlaybackPlace(location, before.index, after.index, fraction)
    }

    companion object {
        fun create(points: List<TrailPoint>): ActivityPlayback? {
            val timed = points.indices.filter { points[it].timestampMillis != null }
            val kept = longestIncreasing(timed) { points[it].timestampMillis ?: 0L }
            // A few repeated or backwards times are skipped. When most disagree, there is no order to play.
            if (kept.size < 2 || kept.size * 2 < timed.size) return null
            return ActivityPlayback(
                kept.mapIndexed { position, index ->
                    val previous = if (position == 0) index else kept[position - 1]
                    Sample(
                        index = index,
                        location = points[index].location,
                        time = points[index].timestampMillis ?: 0L,
                        afterGap = points.hasGapBetween(previous, index),
                    )
                },
            )
        }

        private fun List<TrailPoint>.hasGapBetween(
            previous: Int,
            next: Int,
        ): Boolean =
            (previous + 1..next).any { index ->
                val point = this[index]
                point.startsNewSegment || point.hasPlaybackDiscontinuity || point.timestampMillis == null
            }

        /** The longest run of [indices], in order, whose times strictly increase, so one bad time costs one point. */
        private fun longestIncreasing(
            indices: List<Int>,
            time: (Int) -> Long,
        ): List<Int> {
            val previous = IntArray(indices.size)
            // For each run length, the position whose time ends such a run the earliest.
            val ends = mutableListOf<Int>()
            indices.forEachIndexed { position, index ->
                val found = ends.binarySearchBy(time(index)) { time(indices[it]) }
                val length = if (found >= 0) found else -found - 1
                previous[position] = if (length == 0) -1 else ends[length - 1]
                // The first of several equal times is kept.
                if (length == ends.size) {
                    ends += position
                } else if (found < 0) {
                    ends[length] = position
                }
            }
            val run = ArrayList<Int>(ends.size)
            var position = ends.lastOrNull() ?: -1
            while (position >= 0) {
                run += indices[position]
                position = previous[position]
            }
            return run.asReversed()
        }
    }
}
