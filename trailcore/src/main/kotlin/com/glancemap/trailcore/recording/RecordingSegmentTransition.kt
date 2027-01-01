package com.glancemap.trailcore.recording

import com.glancemap.trailcore.geo.haversineDistanceMeters

/**
 * Distance across a segment start: a GPS gap counts its capped straight line, and a pause that
 * resumes close enough to be drawn as one continuous line counts the straight line walked, as
 * the saved track does. A pause shown with a grey connector still counts nothing.
 */
fun RecordingPoint.withSegmentTransitionDistance(
    previous: RecordingPoint?,
    activityProfile: String,
): RecordingPoint {
    if (previous == null || !startsNewSegment) return this
    return when {
        segmentStartReason == RecordingSegmentStartReason.GPS_GAP ->
            copy(gapDistanceMeters = recordingGpsGapDistanceMeters(previous, this, activityProfile))
        shouldVisuallyBridgeRecordedPause(previous, this) ->
            copy(gapDistanceMeters = haversineDistanceMeters(previous.location, location))
        else -> this
    }
}

/** Live distance already adds GPS-gap distance through its continuity cap; a joined pause adds it here. */
fun RecordingPoint.bridgedPauseDistanceMeters(): Double =
    gapDistanceMeters
        ?.takeIf {
            it.isFinite() &&
                it >= 0.0 &&
                (
                    segmentStartReason == RecordingSegmentStartReason.MANUAL_PAUSE ||
                        segmentStartReason == RecordingSegmentStartReason.AUTO_PAUSE
                )
        } ?: 0.0

/** Saved-track length of the step into [after]: its gap distance at a segment start, else the straight line. */
fun recordingStepDistanceMeters(
    before: RecordingPoint,
    after: RecordingPoint,
): Double =
    if (after.startsNewSegment) {
        after.gapDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    } else {
        recordingHaversineMeters(before.location, after.location)
    }
