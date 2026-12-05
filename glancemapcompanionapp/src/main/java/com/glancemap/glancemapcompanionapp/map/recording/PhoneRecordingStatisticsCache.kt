package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.PhoneRecordingUiState
import com.glancemap.trailcore.recording.fastestRecordingPointSegmentSpeedMps
import com.glancemap.trailcore.recording.recordingHaversineMeters

internal data class PhoneRecordingStatisticsGeometry(
    val segmentLengths: DoubleArray,
    val cumulativeDistances: DoubleArray,
    val fastestSpeedMps: Double?,
)

/** Keeps exact prefix results when the next published revision identifies its changed tail. */
internal class PhoneRecordingStatisticsCache {
    private var generation: Long? = null
    private var revision: Long? = null
    private var lengths = DoubleArray(0)
    private var cumulative = DoubleArray(0)
    private var fastest = arrayOfNulls<Double>(0)

    fun geometry(state: PhoneRecordingUiState): PhoneRecordingStatisticsGeometry {
        val points = state.points
        if (generation == state.session.generation &&
            revision == state.pointsRevision &&
            cumulative.size == points.size
        ) {
            return PhoneRecordingStatisticsGeometry(lengths, cumulative, fastest.lastOrNull())
        }
        val canReuse =
            generation == state.session.generation &&
                revision == state.pointsBaseRevision &&
                state.pointsChangedFromIndex in 0..minOf(cumulative.size, points.size)
        val changed = if (canReuse) state.pointsChangedFromIndex else 0
        val lengthCount = (points.size - 1).coerceAtLeast(0)
        lengths = if (canReuse) lengths.copyOf(lengthCount) else DoubleArray(lengthCount)
        cumulative = if (canReuse) cumulative.copyOf(points.size) else DoubleArray(points.size)
        fastest = if (canReuse) fastest.copyOf(points.size) else arrayOfNulls(points.size)
        for (index in maxOf(1, changed) until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            val length =
                if (current.startsNewSegment) 0.0 else recordingHaversineMeters(previous.location, current.location)
            lengths[index - 1] = length
            cumulative[index] = cumulative[index - 1] + length
            val segmentFastest = listOf(previous, current).fastestRecordingPointSegmentSpeedMps()
            fastest[index] = maxOfPresent(fastest[index - 1], segmentFastest)
        }
        generation = state.session.generation
        revision = state.pointsRevision
        return PhoneRecordingStatisticsGeometry(lengths, cumulative, fastest.lastOrNull())
    }
}

private fun maxOfPresent(
    first: Double?,
    second: Double?,
): Double? =
    when {
        first == null -> second
        second == null -> first
        else -> maxOf(first, second)
    }
