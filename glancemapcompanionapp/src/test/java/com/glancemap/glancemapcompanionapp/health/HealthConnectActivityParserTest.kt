package com.glancemap.glancemapcompanionapp.health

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
    fun untimedRoutesAndInvalidTracksAreRejected() {
        val untimed = "<trk><trkseg><trkpt lat='1' lon='2'/><trkpt lat='2' lon='3'/></trkseg></trk>"
        assertNull(parseHealthConnectActivity(gpx(untimed)))
        val invalid = "<trk><trkseg><trkpt lat='91' lon='2'><time>2026-01-02T10:00:00Z</time></trkpt></trkseg></trk>"
        assertNull(parseHealthConnectActivity(gpx(invalid)))
    }

    @Test
    fun rejectsOutOfOrderTimesAndDocumentTypes() {
        val track = """<trk><trkseg>
            <trkpt lat="1" lon="2"><time>2026-01-02T10:01:00Z</time></trkpt>
            <trkpt lat="2" lon="3"><time>2026-01-02T10:00:00Z</time></trkpt>
            </trkseg></trk>"""
        assertNull(parseHealthConnectActivity(gpx(track)))
        assertNull(parseHealthConnectActivity("<!DOCTYPE gpx [<!ENTITY x 'unsafe'>]><gpx>&x;</gpx>".toByteArray()))
    }

    private fun gpx(content: String): ByteArray = "<gpx version='1.1'>$content</gpx>".toByteArray()
}
