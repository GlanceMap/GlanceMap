package com.glancemap.trailcore.recording

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The GPS-gap rules phone and watch recordings share through `:trailcore`. */
class RecordingGpsGapSharedTest {
    @Test
    fun plausibleModerateHikeGapStaysInOneSegment() {
        // 150 m in 120 s at 1.25 m/s: above the 40-80 m allowance, but believable walking.
        val before = point(xMeters = 0.0, timeMillis = 0L, speedMps = 1.25f)
        val after = point(xMeters = 150.0, timeMillis = 120_000L, speedMps = 1.25f)

        assertFalse(shouldStartRecordingGpsGapSegment(before, after, 120_000L, HIKE))
    }

    @Test
    fun hikeGapLongerThanTheBridgeLimitStillSplits() {
        val before = point(xMeters = 0.0, timeMillis = 0L, speedMps = 1.25f)
        val after = point(xMeters = 250.0, timeMillis = 200_000L, speedMps = 1.25f)

        assertTrue(shouldStartRecordingGpsGapSegment(before, after, 200_000L, HIKE))
    }

    @Test
    fun savedStepDistanceCountsGapDistanceOnlyAtASegmentStart() {
        val before = point(xMeters = 0.0, timeMillis = 0L)
        val split =
            point(xMeters = 400.0, timeMillis = 300_000L).copy(
                startsNewSegment = true,
                segmentStartReason = RecordingSegmentStartReason.GPS_GAP,
                gapDistanceMeters = 320.0,
            )

        assertEquals(320.0, recordingStepDistanceMeters(before, split), 0.0)
        assertEquals(0.0, recordingStepDistanceMeters(before, split.copy(gapDistanceMeters = null)), 0.0)
        assertEquals(400.0, recordingStepDistanceMeters(before, split.copy(startsNewSegment = false)), 0.5)
        assertEquals(320.0, recordingCanonicalPathDistance(listOf(before, split)), 0.0)
    }

    @Test
    fun gpxCarriesGapDistanceAndSatelliteEvidence() {
        val split =
            point(xMeters = 0.0, timeMillis = 0L).copy(
                startsNewSegment = true,
                segmentStartReason = RecordingSegmentStartReason.GPS_GAP,
                gapDistanceMeters = 125.5,
                gnssSatellitesUsed = 28,
                gnssUsedCn0AvgDbHz = 31.25f,
            )
        val gpx =
            encodeRecordedTraceAsGpx("Walk", listOf(point(xMeters = 0.0, timeMillis = 0L), split))
                .toString(Charsets.UTF_8)

        assertTrue(gpx.contains("<gmap:gapDistanceMeters>125.50</gmap:gapDistanceMeters>"))
        assertTrue(gpx.contains("<gmap:gnssSatellitesUsed>28</gmap:gnssSatellitesUsed>"))
        assertTrue(gpx.contains("<gmap:gnssUsedCn0AvgDbHz>31.25</gmap:gnssUsedCn0AvgDbHz>"))
    }

    private fun point(
        xMeters: Double,
        timeMillis: Long,
        speedMps: Float? = null,
    ) = RecordingPoint(
        location = GeoPoint(0.0, xMeters / METERS_PER_DEGREE_AT_EQUATOR),
        elevationMeters = null,
        timeMillis = timeMillis,
        accuracyMeters = 8f,
        speedMps = speedMps,
    )

    private companion object {
        const val HIKE = RecordingSettings.ACTIVITY_PROFILE_HIKE
        const val METERS_PER_DEGREE_AT_EQUATOR = 111_194.9266
    }
}
