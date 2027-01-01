package com.glancemap.glancemapcompanionapp.health

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.encodeRecordedTraceAsGpx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class HealthConnectActivityParserTest {
    @Test
    fun recordedTrackPreservesTimedRouteAndProfile() {
        val activity =
            parseHealthConnectActivity(
                gpx(
                    """
                    <trk><type>bike</type><trkseg>
                      <trkpt lat="48.1" lon="2.1"><ele>120</ele><time>2026-01-02T10:00:00Z</time></trkpt>
                      <trkpt lat="48.2" lon="2.2"><ele>130</ele><time>2026-01-02T10:02:00Z</time></trkpt>
                    </trkseg></trk>
                    """,
                ),
            )!!
        assertEquals(2, activity.points.size)
        assertEquals(Instant.parse("2026-01-02T10:00:00Z"), activity.points.first().time)
        assertEquals(130.0, activity.points.last().altitudeMeters!!, 0.0)
        assertEquals("bike", activity.profile)
    }

    @Test
    fun untimedRoutesAreRejected() {
        val untimed = "<trk><trkseg><trkpt lat='1' lon='2'/><trkpt lat='2' lon='3'/></trkseg></trk>"
        assertNull(parseHealthConnectActivity(gpx(untimed)))
    }

    @Test
    fun aFewBadPointsAreSkippedInsteadOfTheWholeActivity() {
        val times = listOf("10:00:00", "10:01:00", "10:01:00", "09:00:00", "not a time", "10:02:00", "10:03:00")
        val activity = requireNotNull(parseHealthConnectActivity(gpx(track(times))))
        assertEquals(listOf(0, 1, 5, 6), activity.points.map { it.latitude.toInt() })

        val badPlace = track(listOf("10:00:00", "10:01:00", "10:02:00")).replace("lat='1.0'", "lat='91'")
        assertEquals(2, parseHealthConnectActivity(gpx(badPlace))?.points?.size)
        // One time far ahead costs that point, not every point after it.
        val ahead = track(listOf("10:00:00", "23:00:00", "10:02:00", "10:03:00"))
        assertEquals(3, parseHealthConnectActivity(gpx(ahead))?.points?.size)
    }

    @Test
    fun mostlyDisorderedTimesAndDocumentTypesAreRejected() {
        val backwards = listOf("10:05:00", "10:04:00", "10:03:00", "10:02:00", "10:01:00")
        assertNull(parseHealthConnectActivity(gpx(track(backwards))))
        assertNull(parseHealthConnectActivity("<!DOCTYPE gpx [<!ENTITY x 'unsafe'>]><gpx>&x;</gpx>".toByteArray()))
    }

    @Test
    fun theEncodersMeasurementsAndPausesAreRead() {
        val points =
            listOf(
                recorded(0),
                recorded(60).copy(heartRateBpm = 120, cadenceSpm = 100, powerWatts = 200, speedMps = 1.5f),
                recorded(120).copy(startsNewSegment = true, segmentStartReason = "MANUAL_PAUSE"),
                recorded(180).copy(startsNewSegment = true, segmentStartReason = "GPS_GAP"),
                recorded(240).copy(startsNewSegment = true, segmentStartReason = "AUTO_PAUSE"),
            )
        val activity = requireNotNull(parseHealthConnectActivity(encodeRecordedTraceAsGpx("Test", points)))
        val measured = activity.points[1]
        assertEquals(120L, measured.heartRateBpm)
        assertEquals(100.0, requireNotNull(measured.cadence), 0.0)
        assertEquals(200.0, requireNotNull(measured.powerWatts), 0.0)
        assertEquals(1.5, requireNotNull(measured.speedMps), 0.0)
        assertNull(activity.points[0].heartRateBpm)
        assertEquals(listOf(false, false, true, false, true), activity.points.map { it.isAfterPause })
    }

    @Test
    fun aPauseEndingAtASkippedPointEndsAtTheNextOne() {
        val pause = "<extensions><segmentStartReason>AUTO_PAUSE</segmentStartReason></extensions>"
        val points = track(listOf("10:00:00", "10:01:00", "10:01:00", "10:09:00"))
        val third = points.lastIndexOf("<time>2026-01-02T10:01:00Z</time>")
        val activity = parseHealthConnectActivity(gpx(points.substring(0, third) + pause + points.substring(third)))
        assertEquals(listOf(false, false, true), activity?.points?.map { it.isAfterPause })
    }

    private fun recorded(seconds: Long): RecordingPoint {
        val location = GeoPoint(45.0 + seconds / 60_000.0, 6.0)
        return RecordingPoint(location, 1_000.0, seconds * 1_000, 5f, null)
    }

    private fun track(times: List<String>): String =
        times
            .mapIndexed { index, time ->
                "<trkpt lat='$index.0' lon='2'><time>2026-01-02T${time}Z</time></trkpt>"
            }.joinToString("", "<trk><trkseg>", "</trkseg></trk>")

    private fun gpx(content: String): ByteArray = "<gpx version='1.1'>$content</gpx>".toByteArray()
}
