package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.trailcore.geo.GeoPoint

/**
 * Immutable views keep drawing on the Mapsforge thread without copying canonical coordinates. Points before
 * [changedFrom] are the same as in the geometry of [baseRevision].
 */
internal class RecordingTraceGeometry(
    val points: List<RecordedTracePoint>,
    val segmentStarts: List<Int>,
    val revision: Long,
    val startedAtMillis: Long?,
    private val baseRevision: Long? = null,
    private val changedFrom: Int = 0,
) {
    val segments: List<List<GeoPoint>> =
        object : AbstractList<List<GeoPoint>>() {
            override val size: Int = segmentStarts.size

            override fun get(index: Int): List<GeoPoint> {
                val start = segmentStarts[index]
                val end = segmentStarts.getOrNull(index + 1) ?: points.size
                return object : AbstractList<GeoPoint>() {
                    override val size: Int = end - start

                    override fun get(index: Int): GeoPoint {
                        checkElementIndex(index)
                        return points[start + index].location
                    }

                    private fun checkElementIndex(index: Int) {
                        if (index !in 0 until size) throw IndexOutOfBoundsException(index.toString())
                    }
                }
            }
        }

    /** How many points at the start are the same as in [shown], the geometry the map shows now. */
    fun unchangedPointsSince(shown: RecordingTraceGeometry?): Int =
        when {
            shown == null || shown.startedAtMillis != startedAtMillis -> 0
            shown.revision == revision -> points.size
            shown.revision == baseRevision -> changedFrom
            else -> 0
        }
}

internal fun prepareRecordingTraceGeometry(
    state: TraceRecordingUiState,
    previous: RecordingTraceGeometry?,
): RecordingTraceGeometry {
    if (previous != null && previous.points === state.points && previous.startedAtMillis == state.startedAtMillis) {
        return if (previous.revision == state.pointsRevision) {
            previous
        } else {
            RecordingTraceGeometry(
                points = state.points,
                segmentStarts = previous.segmentStarts,
                revision = state.pointsRevision,
                startedAtMillis = state.startedAtMillis,
                baseRevision = previous.revision,
                changedFrom = state.points.size,
            )
        }
    }
    val continuesSession =
        previous != null &&
            previous.startedAtMillis == state.startedAtMillis &&
            state.pointsRevision == previous.revision + 1L
    val changedFrom =
        if (
            previous != null &&
            continuesSession &&
            state.pointsChangedFromIndex in 0..minOf(previous.points.size, state.points.size)
        ) {
            state.pointsChangedFromIndex
        } else {
            // Missed updates, restore and new sessions rebuild rather than trusting a stale prefix.
            0
        }
    return RecordingTraceGeometry(
        points = state.points,
        segmentStarts = recordingTraceSegmentStarts(state.points, previous?.segmentStarts, changedFrom),
        revision = state.pointsRevision,
        startedAtMillis = state.startedAtMillis,
        baseRevision = previous?.revision,
        changedFrom = changedFrom,
    )
}

private fun recordingTraceSegmentStarts(
    points: List<RecordedTracePoint>,
    previousStarts: List<Int>?,
    changedFrom: Int,
): List<Int> =
    buildList {
        if (points.isNotEmpty()) {
            add(0)
            previousStarts?.forEach { start ->
                if (start in 1 until changedFrom) add(start)
            }
            for (index in maxOf(1, changedFrom) until points.size) {
                if (startsRecordedTraceSegment(points[index - 1], points[index])) add(index)
            }
        }
    }

/** Display-only straight connectors between independently recorded segments. */
internal fun <T> recordingGapConnectors(segments: List<List<T>>): List<List<T>> =
    segments.zipWithNext().mapNotNull { (before, after) ->
        val end = before.lastOrNull()
        val start = after.firstOrNull()
        if (end == null || start == null || end == start) null else listOf(end, start)
    }
