package com.glancemap.glancemapcompanionapp.map.gpx

/** A live recording in two parts: its [settled] line, which rarely changes, and its short [tail]. */
internal data class PhoneLiveRecordingSplit(
    val settled: PhoneMapGpxOverlay,
    val tail: PhoneMapGpxOverlay,
)

/**
 * Splits a live recording so that a new position only sends a few hundred points to the online map, not the whole
 * hike. The settled part ends at a multiple of [PHONE_RECORDING_SETTLED_STEP] points, before the points that this
 * revision changed; both parts hold the point where they meet.
 */
internal fun PhoneMapGpxOverlay.splitLiveRecording(): PhoneLiveRecordingSplit {
    val lastUnchanged = (renderStartIndex - 1).coerceAtLeast(0)
    val meetingPoint = lastUnchanged - lastUnchanged % PHONE_RECORDING_SETTLED_STEP
    val before = segments.mapNotNull { it.part(0, meetingPoint - it.firstIndex + 1) }
    val after = segments.mapNotNull { it.part(meetingPoint - it.firstIndex, it.points.size) }
    return PhoneLiveRecordingSplit(
        settled = copy(segments = before, renderRevision = meetingPoint.toLong()),
        tail = copy(segments = after),
    )
}

private val PhoneMapRouteSegment.firstIndex: Int get() = recordingStartIndex ?: 0

/** The points from [start] up to [end], or null when that is no line. */
private fun PhoneMapRouteSegment.part(
    start: Int,
    end: Int,
): PhoneMapRouteSegment? {
    val from = start.coerceIn(0, points.size)
    val to = end.coerceIn(from, points.size)
    return when {
        to - from < 2 -> null
        to - from == points.size -> this
        else ->
            copy(
                points = points.subList(from, to),
                elevationMeters = if (elevationMeters.isEmpty()) elevationMeters else elevationMeters.subList(from, to),
                recordingStartIndex = firstIndex + from,
            )
    }
}

internal const val PHONE_RECORDING_SETTLED_STEP = 256
